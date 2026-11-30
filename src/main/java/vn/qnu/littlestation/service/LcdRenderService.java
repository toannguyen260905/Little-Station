package vn.qnu.littlestation.service;

import org.springframework.stereotype.Service;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.model.FireSnapshot;
import vn.qnu.littlestation.model.LunarDate;
import vn.qnu.littlestation.model.ScreenKind;
import vn.qnu.littlestation.model.WeatherData;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Emulates the exact 16x2 character LCD display logic from station_main.h
 * for live dashboard preview and hardware synchronization.
 */
@Service
public class LcdRenderService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String[] DAYS = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};

    private final LunarCalendarService lunarService;

    public LcdRenderService(LunarCalendarService lunarService) {
        this.lunarService = lunarService;
    }

    public List<String> render(
            DeviceConfig config,
            int activeIndex,
            FireSnapshot fire,
            int activeAlerts,
            boolean showAlertOverlay,
            boolean sensorOk,
            double temp,
            double humidity,
            long validReadings,
            double tempMin,
            double tempMax,
            double humMin,
            double humMax,
            WeatherData weather,
            boolean weatherStale,
            boolean wifiConnected,
            String ssid,
            String ip,
            boolean apActive,
            String apIp,
            long uptimeSeconds
    ) {
        if (fire.remainingMs() > 0) {
            boolean isTest = "test".equals(fire.source());
            return twoLines(
                    isTest ? "FIRE ALERT TEST" : "FIRE DETECTED",
                    isTest ? "5-second test" : "Check area now"
            );
        }

        if (showAlertOverlay && activeAlerts != 0) {
            return renderAlertLines(config, activeAlerts);
        }

        if (config.getScreens().isEmpty()) {
            return twoLines("Little Station", "No screens");
        }

        int safeIdx = Math.max(0, Math.min(activeIndex, config.getScreens().size() - 1));
        DeviceConfig.ScreenConfig screen = config.getScreens().get(safeIdx);
        ScreenKind kind = ScreenKind.fromCode(screen.getKind());
        if (kind == null) kind = ScreenKind.CALENDAR;

        ZonedDateTime nowVn = ZonedDateTime.now(VIETNAM_ZONE);
        return switch (kind) {
            case CALENDAR -> {
                LunarDate lunar = lunarService.convertSolarToLunar(
                        nowVn.getDayOfMonth(), nowVn.getMonthValue(), nowVn.getYear(), 7.0
                );
                String l1 = String.format(Locale.US, "%02d:%02d %02d/%02d/%02d",
                        nowVn.getHour(), nowVn.getMinute(), nowVn.getDayOfMonth(),
                        nowVn.getMonthValue(), nowVn.getYear() % 100);
                String l2 = String.format(Locale.US, "L:%02d/%02d/%04d%s",
                        lunar.day(), lunar.month(), lunar.year(), lunar.leap() ? " N" : "");
                yield twoLines(l1, l2);
            }
            case CLOCK_SECONDS -> {
                int dow = nowVn.getDayOfWeek().getValue() % 7;
                String l1 = String.format(Locale.US, "%s %02d/%02d/%02d",
                        DAYS[dow], nowVn.getDayOfMonth(), nowVn.getMonthValue(), nowVn.getYear() % 100);
                String l2 = String.format(Locale.US, "    %02d:%02d:%02d",
                        nowVn.getHour(), nowVn.getMinute(), nowVn.getSecond());
                yield twoLines(l1, l2);
            }
            case WEATHER_NOW -> renderWeather(weather, weatherStale, -1, wifiConnected);
            case FORECAST -> renderWeather(weather, weatherStale, screen.getHour() - 1, wifiConnected);
            case ENVIRONMENT -> {
                if (!sensorOk) yield twoLines("DHT11: ERROR", "Check wiring");
                yield twoLines(
                        String.format(Locale.US, "Temp: %5.1f C", temp),
                        String.format(Locale.US, "RH: %5.1f %%", humidity)
                );
            }
            case CUSTOM_TEXT -> twoLines(screen.getLine1(), screen.getLine2());
            case NETWORK_IP -> {
                if (wifiConnected) yield twoLines("WiFi IP address", ip);
                if (apActive) yield twoLines("Setup IP address", apIp);
                yield twoLines("WiFi: OFFLINE", "No IP assigned");
            }
            case ALERT_STATUS -> renderAlertLines(config, activeAlerts);
            case SENSOR_STATS -> {
                if (validReadings == 0) yield twoLines("No readings yet", "Waiting sensor");
                yield twoLines(
                        String.format(Locale.US, "T:%.1f-%.1fC", tempMin, tempMax),
                        String.format(Locale.US, "H:%.0f-%.0f%%", humMin, humMax)
                );
            }
            case DEVICE_STATUS -> {
                if (apActive && !wifiConnected) yield twoLines("AP:IOT-CALENDAR", apIp);
                String l1 = wifiConnected ? "WiFi:" + ssid : "WiFi: OFFLINE";
                String l2 = String.format(Locale.US, "DHT:%s %ds", sensorOk ? "OK" : "ERR", uptimeSeconds);
                yield twoLines(l1, l2);
            }
        };
    }

    private List<String> renderWeather(WeatherData weather, boolean stale, int forecastIndex, boolean wifiConnected) {
        if (!weather.valid()) {
            return twoLines("Outdoor weather", wifiConnected ? "Loading weather" : "Waiting for WiFi");
        }
        if (forecastIndex < 0) {
            String l1 = String.format(Locale.US, "Outdoor: %4.1fC%s", weather.temperature(), stale ? " *" : "");
            String l2 = String.format(Locale.US, "%s %-5s RH:%d%%",
                    WeatherService.weatherGlyph(weather.code(), weather.day()),
                    WeatherService.weatherLabel(weather.code(), weather.day()),
                    weather.humidity());
            return twoLines(l1, l2);
        }
        long nowSec = Instant.now().getEpochSecond();
        List<WeatherData.HourWeather> upcoming = weather.hours().stream()
                .filter(h -> h.at() > nowSec)
                .toList();
        if (forecastIndex >= upcoming.size()) {
            return twoLines("Forecast expired", "Waiting for data");
        }
        WeatherData.HourWeather h = upcoming.get(forecastIndex);
        ZonedDateTime at = Instant.ofEpochSecond(h.at()).atZone(VIETNAM_ZONE);
        String l1 = String.format(Locale.US, "%02d/%02d %02dh %4.1fC%s",
                at.getDayOfMonth(), at.getMonthValue(), at.getHour(), h.temperature(), stale ? "*" : "");
        String rain = h.rain() == null ? "--" : (h.rain() + "%");
        String l2 = String.format(Locale.US, "%s %-5s R:%s",
                WeatherService.weatherGlyph(h.code(), h.day()),
                WeatherService.weatherLabel(h.code(), h.day()),
                rain);
        return twoLines(l1, l2);
    }

    private List<String> renderAlertLines(DeviceConfig config, int activeAlerts) {
        if (!config.getPro().isAlertsEnabled()) {
            return twoLines("Alerts: OFF", "Set up on web");
        }
        if (activeAlerts != 0) {
            String detail = (activeAlerts & AlertEngineService.BIT_SENSOR_FAULT) != 0 ? "Sensor error"
                    : (activeAlerts & AlertEngineService.BIT_HIGH_TEMP) != 0 ? "High temperature"
                    : (activeAlerts & AlertEngineService.BIT_HIGH_HUM) != 0 ? "High humidity"
                    : "Low humidity";
            return twoLines("! ALERT", detail);
        }
        return twoLines("No active alerts", "Monitoring...");
    }

    private static List<String> twoLines(String line1, String line2) {
        return List.of(pad16(line1), pad16(line2));
    }

    private static String pad16(String text) {
        String s = text == null ? "" : text;
        if (s.length() > 16) return s.substring(0, 16);
        return String.format("%-16s", s);
    }
}
