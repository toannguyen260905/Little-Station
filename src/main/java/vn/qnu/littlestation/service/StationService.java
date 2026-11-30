package vn.qnu.littlestation.service;

import jakarta.annotation.PostConstruct;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.dto.ActionRequest;
import vn.qnu.littlestation.dto.TelemetryIngestRequest;
import vn.qnu.littlestation.exception.ApiException;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.model.FireSnapshot;
import vn.qnu.littlestation.model.WeatherData;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StationService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final StationProperties props;
    private final ConfigService configService;
    private final WeatherService weatherService;
    private final AlertEngineService alertEngineService;
    private final HistoryService historyService;
    private final FlameAlertService flameAlertService;
    private final LcdRenderService lcdRenderService;
    private final WifiService wifiService;

    private final long bootTimeMs = System.currentTimeMillis();

    private volatile int activePage = 0;
    private volatile long lastInteractionMs = bootTimeMs;
    private volatile long lastAdvanceMs = bootTimeMs;
    private volatile long alertOverlayUntilMs = 0L;
    private volatile double temperature = 29.2;
    private volatile double humidity = 66.0;
    private volatile boolean sensorOk = true;
    private volatile long lastHardwareTelemetryMs = 0L;

    public StationService(
            StationProperties props,
            ConfigService configService,
            WeatherService weatherService,
            AlertEngineService alertEngineService,
            HistoryService historyService,
            FlameAlertService flameAlertService,
            LcdRenderService lcdRenderService,
            WifiService wifiService
    ) {
        this.props = props;
        this.configService = configService;
        this.weatherService = weatherService;
        this.alertEngineService = alertEngineService;
        this.historyService = historyService;
        this.flameAlertService = flameAlertService;
        this.lcdRenderService = lcdRenderService;
        this.wifiService = wifiService;
    }

    @PostConstruct
    public void init() {
        DeviceConfig config = configService.getConfig();
        this.activePage = findFirstEnabledScreen(config);
        weatherService.configure(config.getLatitude(), config.getLongitude(), config.getWeatherMinutes());
        weatherService.refreshIfDue(true);
        sampleEnvironment(temperature, humidity, true);
    }

    public long uptimeMs() {
        return Math.max(0L, System.currentTimeMillis() - bootTimeMs);
    }

    public synchronized DeviceConfig saveConfig(DeviceConfig incoming) {
        ConfigService.SaveResult result = configService.updateConfig(incoming);
        DeviceConfig updated = result.config();
        if (result.alarmChanged()) {
            alertEngineService.resetEngineState();
        }
        if (activePage >= updated.getScreens().size() || !updated.getScreens().get(activePage).isEnabled()) {
            activePage = findFirstEnabledScreen(updated);
        }
        weatherService.configure(updated.getLatitude(), updated.getLongitude(), updated.getWeatherMinutes());
        weatherService.refreshIfDue(false);
        markInteraction();
        return updated;
    }

    public synchronized void handleAction(ActionRequest request) {
        if (request == null || request.action() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid action.");
        }
        DeviceConfig config = configService.getConfig();
        switch (request.action()) {
            case "next" -> {
                markInteraction();
                advanceScreen(config);
            }
            case "test-fire" -> {
                flameAlertService.triggerTest(config, System.currentTimeMillis());
            }
            case "show" -> {
                Integer idx = request.index();
                if (idx == null || idx < 0 || idx >= config.getScreens().size()
                        || !config.getScreens().get(idx).isEnabled()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "The requested screen is missing or disabled.");
                }
                activePage = idx;
                markInteraction();
            }
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid action.");
        }
    }

    public synchronized void ingestHardwareTelemetry(TelemetryIngestRequest payload) {
        if (payload == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid request data.");
        }
        lastHardwareTelemetryMs = System.currentTimeMillis();
        wifiService.updateFromTelemetry(payload.ssid(), payload.ip(), payload.rssi());

        if (payload.temperature() != null && payload.humidity() != null
                && Double.isFinite(payload.temperature()) && Double.isFinite(payload.humidity())) {
            this.temperature = payload.temperature();
            this.humidity = payload.humidity();
            this.sensorOk = true;
        } else if (payload.temperature() != null || payload.humidity() != null) {
            this.sensorOk = false;
        }

        sampleEnvironment(this.temperature, this.humidity, this.sensorOk);

        if (payload.flameActive() != null || payload.flamePulse() != null) {
            flameAlertService.updateSensorInput(
                    Boolean.TRUE.equals(payload.flameActive()),
                    Boolean.TRUE.equals(payload.flamePulse()),
                    configService.getConfig(),
                    System.currentTimeMillis()
            );
        }
    }

    public synchronized void runSimulatedTick() {
        long nowMs = System.currentTimeMillis();
        // Pause simulation for 15 seconds whenever real ESP32 hardware pushes telemetry.
        if (props.isSimulationEnabled() && (nowMs - lastHardwareTelemetryMs) > 15_000L) {
            double phase = (nowMs / 1000.0) / 45.0;
            this.temperature = Math.round((28.8 + Math.sin(phase) * 1.4) * 10.0) / 10.0;
            this.humidity = Math.round((65.0 + Math.cos(phase * 0.7) * 4.5) * 10.0) / 10.0;
            this.sensorOk = true;
            sampleEnvironment(this.temperature, this.humidity, true);
        }

        DeviceConfig config = configService.getConfig();
        long idleMs = nowMs - lastInteractionMs;
        if (config.getHomeSeconds() > 0 && idleMs >= config.getHomeSeconds() * 1000L) {
            activePage = findFirstEnabledScreen(config);
        } else if (config.getAutoSeconds() > 0 && (nowMs - lastAdvanceMs) >= config.getAutoSeconds() * 1000L) {
            advanceScreen(config);
        }
    }

    private void sampleEnvironment(double temp, double hum, boolean valid) {
        long nowMs = System.currentTimeMillis();
        long epochSec = Instant.now().getEpochSecond();
        long upMs = uptimeMs();
        DeviceConfig config = configService.getConfig();

        int beforeMask = alertEngineService.getActiveMask();
        int afterMask = alertEngineService.recordEvaluation(temp, hum, valid, config, epochSec, upMs);
        if ((afterMask & ~beforeMask) != 0) {
            alertOverlayUntilMs = nowMs + 5000L;
        }
        historyService.recordReading(temp, hum, valid, epochSec, upMs);
    }

    public Map<String, Object> buildStateResponse() {
        long nowMs = System.currentTimeMillis();
        long epochSec = Instant.now().getEpochSecond();
        long uptimeSec = uptimeMs() / 1000L;
        DeviceConfig config = configService.getConfig();

        int safePage = (activePage >= 0 && activePage < config.getScreens().size())
                ? activePage : findFirstEnabledScreen(config);
        String activeTitle = config.getScreens().isEmpty() ? "" : config.getScreens().get(safePage).getTitle();

        boolean nightActive = isNightActive(config);
        long idleMs = Math.max(0L, nowMs - lastInteractionMs);
        boolean wake = idleMs < 30_000L;
        FireSnapshot fire = flameAlertService.getSnapshot(config, nowMs);
        boolean backlightEffective = fire.remainingMs() > 0 || (config.isBacklight() && (!nightActive || wake));
        long wakeSeconds = (nightActive && config.isBacklight() && wake) ? (30_000L - idleMs + 999L) / 1000L : 0L;

        WeatherData weather = weatherService.getCurrent();
        boolean weatherStale = weatherService.isStale();
        int activeAlerts = alertEngineService.getActiveMask();

        List<String> lcdLines = lcdRenderService.render(
                config, safePage, fire, activeAlerts, nowMs < alertOverlayUntilMs,
                sensorOk, temperature, humidity,
                historyService.getValidReadings(),
                historyService.getRunningTempMin(), historyService.getRunningTempMax(),
                historyService.getRunningHumMin(), historyService.getRunningHumMax(),
                weather, weatherStale,
                wifiService.isConnected(), wifiService.getCurrentSsid(), wifiService.getCurrentIp(),
                wifiService.isApActive(), wifiService.getApIp(), uptimeSec
        );

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("uptime", uptimeSec);
        root.put("freeHeap", Runtime.getRuntime().freeMemory());
        root.put("timeValid", true);
        root.put("epoch", epochSec);
        root.put("activeIndex", safePage);
        root.put("activeTitle", activeTitle);
        root.put("lcdOnline", true);

        Map<String, Object> pro = new LinkedHashMap<>();
        pro.put("activeAlerts", activeAlerts);
        pro.put("historyCount", historyService.getStoredCount());
        pro.put("nightActive", nightActive);
        pro.put("backlightEffective", backlightEffective);
        pro.put("touchIdleSeconds", idleMs / 1000L);
        pro.put("wakeSeconds", wakeSeconds);
        pro.put("readings", historyService.getValidReadings());
        if (historyService.getValidReadings() > 0) {
            pro.put("tempMin", historyService.getRunningTempMin());
            pro.put("tempMax", historyService.getRunningTempMax());
            pro.put("humMin", historyService.getRunningHumMin());
            pro.put("humMax", historyService.getRunningHumMax());
        }
        root.put("pro", pro);

        root.put("diagnostics", Map.of("proChecks", true, "fireChecks", true));
        root.put("fire", fire);
        root.put("lcd", lcdLines);

        Map<String, Object> sensor = new LinkedHashMap<>();
        sensor.put("ok", sensorOk);
        if (sensorOk) {
            sensor.put("temperature", temperature);
            sensor.put("humidity", humidity);
        }
        root.put("sensor", sensor);

        Map<String, Object> network = new LinkedHashMap<>();
        network.put("connected", wifiService.isConnected());
        network.put("ssid", wifiService.isConnected() ? wifiService.getCurrentSsid() : "");
        network.put("ip", wifiService.isConnected() ? wifiService.getCurrentIp() : "");
        network.put("rssi", wifiService.isConnected() ? wifiService.getCurrentRssi() : 0);
        network.put("ap", wifiService.isApActive());
        network.put("apIp", wifiService.getApIp());
        root.put("network", network);

        Map<String, Object> weatherMap = new LinkedHashMap<>();
        weatherMap.put("valid", weather.valid());
        if (weather.valid()) {
            weatherMap.put("temperature", weather.temperature());
            weatherMap.put("humidity", weather.humidity());
            weatherMap.put("code", weather.code());
            weatherMap.put("day", weather.day());
            weatherMap.put("stale", weatherStale);
            weatherMap.put("observedAt", weather.observedAt());

            List<Map<String, Object>> upcomingHours = new ArrayList<>();
            for (WeatherData.HourWeather h : weather.hours()) {
                if (h.at() <= epochSec) continue;
                Map<String, Object> hm = new LinkedHashMap<>();
                hm.put("at", h.at());
                hm.put("temperature", h.temperature());
                hm.put("code", h.code());
                hm.put("day", h.day());
                hm.put("rain", h.rain());
                upcomingHours.add(hm);
                if (upcomingHours.size() == 6) break;
            }
            weatherMap.put("hours", upcomingHours);
        }
        root.put("weather", weatherMap);
        root.put("config", config);
        return root;
    }

    private boolean isNightActive(DeviceConfig config) {
        DeviceConfig.ProSettings pro = config.getPro();
        if (!pro.isNightEnabled()) return false;
        ZonedDateTime nowVn = ZonedDateTime.now(VIETNAM_ZONE);
        int minute = nowVn.getHour() * 60 + nowVn.getMinute();
        int start = pro.getNightStart();
        int end = pro.getNightEnd();
        return start < end ? (minute >= start && minute < end) : (minute >= start || minute < end);
    }

    private void markInteraction() {
        long now = System.currentTimeMillis();
        lastInteractionMs = now;
        lastAdvanceMs = now;
        alertOverlayUntilMs = 0L;
    }

    private void advanceScreen(DeviceConfig config) {
        List<DeviceConfig.ScreenConfig> screens = config.getScreens();
        if (screens.isEmpty()) return;
        for (int i = 0; i < screens.size(); i++) {
            activePage = (activePage + 1) % screens.size();
            if (screens.get(activePage).isEnabled()) break;
        }
        lastAdvanceMs = System.currentTimeMillis();
    }

    private int findFirstEnabledScreen(DeviceConfig config) {
        List<DeviceConfig.ScreenConfig> screens = config.getScreens();
        for (int i = 0; i < screens.size(); i++) {
            if (screens.get(i).isEnabled()) return i;
        }
        return 0;
    }
}
