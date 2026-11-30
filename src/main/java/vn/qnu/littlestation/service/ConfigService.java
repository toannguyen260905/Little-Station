package vn.qnu.littlestation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.exception.ApiException;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.model.ScreenKind;
import vn.qnu.littlestation.repository.ConfigRepository;

import java.util.List;

@Service
public class ConfigService {

    private final ConfigRepository repository;
    private final StationProperties props;
    private final ObjectMapper mapper;
    private volatile DeviceConfig currentConfig;

    public ConfigService(ConfigRepository repository, StationProperties props, ObjectMapper mapper) {
        this.repository = repository;
        this.props = props;
        this.mapper = mapper;
    }

    @PostConstruct
    public synchronized void init() {
        DeviceConfig loaded = repository.findConfigJson()
                .map(this::tryParse)
                .orElse(null);

        if (loaded == null) {
            loaded = DeviceConfig.createDefault(
                    props.getDefaultLocation(),
                    props.getDefaultLatitude(),
                    props.getDefaultLongitude()
            );
            persist(loaded);
        } else {
            ensureNetworkIpScreen(loaded);
        }
        this.currentConfig = loaded;
    }

    public DeviceConfig getConfig() {
        return currentConfig;
    }

    public String getConfigJson() {
        try {
            return mapper.writeValueAsString(currentConfig);
        } catch (JsonProcessingException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to serialize station configuration.");
        }
    }

    public synchronized SaveResult updateConfig(DeviceConfig incoming) {
        validate(incoming);

        DeviceConfig existing = this.currentConfig;
        if (incoming.getRevision() != existing.getRevision()) {
            throw new ApiException(HttpStatus.CONFLICT, "Settings changed elsewhere. Reload before saving.");
        }

        boolean alarmChanged = isAlarmConfigChanged(existing.getPro(), incoming.getPro());
        incoming.setSchema(1);
        incoming.setRevision(existing.getRevision() + 1);
        persist(incoming);
        this.currentConfig = incoming;
        return new SaveResult(incoming, alarmChanged);
    }

    public void validate(DeviceConfig c) {
        if (c == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid request data.");
        }
        if (!isSafeText(c.getName(), 63, false) || c.getName().isEmpty()
                || !isSafeText(c.getLocation(), 79, false) || c.getLocation().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Device or location name is empty or too long.");
        }
        if (!Double.isFinite(c.getLatitude()) || !Double.isFinite(c.getLongitude())
                || Math.abs(c.getLatitude()) > 90 || Math.abs(c.getLongitude()) > 180) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid coordinates.");
        }
        int minutes = c.getWeatherMinutes();
        int autoSec = c.getAutoSeconds();
        int homeSec = c.getHomeSeconds();
        if (minutes < 10 || minutes > 60
                || (autoSec != 0 && (autoSec < 5 || autoSec > 120))
                || (homeSec != 0 && (homeSec < 10 || homeSec > 600))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid refresh or display interval.");
        }

        DeviceConfig.ProSettings pro = c.getPro();
        if (pro != null) {
            if (!Double.isFinite(pro.getTemperatureHigh()) || pro.getTemperatureHigh() < 0 || pro.getTemperatureHigh() > 60
                    || !Double.isFinite(pro.getHumidityLow()) || !Double.isFinite(pro.getHumidityHigh())
                    || pro.getHumidityLow() < 0 || pro.getHumidityHigh() > 100
                    || (pro.getHumidityHigh() - pro.getHumidityLow()) < 10
                    || pro.getHoldSeconds() < 3 || pro.getHoldSeconds() > 600
                    || pro.getNightStart() < 0 || pro.getNightStart() >= 1440
                    || pro.getNightEnd() < 0 || pro.getNightEnd() >= 1440
                    || (pro.isNightEnabled() && pro.getNightStart() == pro.getNightEnd())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Check alert limits, hold time (3–600 seconds) and quiet hours.");
            }
        }

        List<DeviceConfig.ScreenConfig> screens = c.getScreens();
        if (screens == null || screens.isEmpty() || screens.size() > DeviceConfig.MAX_SCREENS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use between 1 and 16 screens.");
        }

        int enabledCount = 0;
        for (DeviceConfig.ScreenConfig s : screens) {
            if (ScreenKind.fromCode(s.getKind()) == null
                    || s.getHour() < 1 || s.getHour() > 6
                    || !isSafeText(s.getTitle(), 79, false) || s.getTitle().isEmpty()
                    || !isSafeText(s.getLine1(), 16, true)
                    || !isSafeText(s.getLine2(), 16, true)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Invalid screen. LCD messages allow 16 ASCII characters per line.");
            }
            if (s.isEnabled()) {
                enabledCount++;
            }
        }
        if (enabledCount == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enable at least one screen.");
        }
    }

    private boolean isAlarmConfigChanged(DeviceConfig.ProSettings a, DeviceConfig.ProSettings b) {
        return a.isAlertsEnabled() != b.isAlertsEnabled()
                || Double.compare(a.getTemperatureHigh(), b.getTemperatureHigh()) != 0
                || Double.compare(a.getHumidityLow(), b.getHumidityLow()) != 0
                || Double.compare(a.getHumidityHigh(), b.getHumidityHigh()) != 0
                || a.getHoldSeconds() != b.getHoldSeconds();
    }

    private void ensureNetworkIpScreen(DeviceConfig c) {
        boolean hasIp = c.getScreens().stream().anyMatch(s -> s.getKind() == ScreenKind.NETWORK_IP.code());
        if (!hasIp && c.getScreens().size() < DeviceConfig.MAX_SCREENS) {
            c.getScreens().add(new DeviceConfig.ScreenConfig(
                    ScreenKind.NETWORK_IP.code(), 1, true, "Current IP address", "", ""
            ));
            c.setRevision(c.getRevision() + 1);
            persist(c);
        }
    }

    private DeviceConfig tryParse(String json) {
        try {
            DeviceConfig parsed = mapper.readValue(json, DeviceConfig.class);
            validate(parsed);
            return parsed;
        } catch (Exception ex) {
            return null;
        }
    }

    private void persist(DeviceConfig c) {
        try {
            repository.saveConfig(c.getRevision(), mapper.writeValueAsString(c), props.getDefaultSsid());
        } catch (JsonProcessingException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save station configuration.");
        }
    }

    public static boolean isSafeText(String value, int maxLen, boolean asciiOnly) {
        if (value == null || value.length() > maxLen) return false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch < 32 || (asciiOnly && ch > 126)) return false;
        }
        return true;
    }

    public record SaveResult(DeviceConfig config, boolean alarmChanged) {}
}
