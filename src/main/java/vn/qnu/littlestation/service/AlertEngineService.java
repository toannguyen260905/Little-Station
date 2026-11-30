package vn.qnu.littlestation.service;

import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.AlertEvent;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.repository.AlertRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Environmental alert engine with hold delay, 1 C / 3% RH hysteresis,
 * sensor-fault tracking (3 consecutive invalid reads), and state-change persistence.
 */
@Service
public class AlertEngineService {

    public static final int BIT_HIGH_TEMP = 1;
    public static final int BIT_LOW_HUM = 2;
    public static final int BIT_HIGH_HUM = 4;
    public static final int BIT_SENSOR_FAULT = 8;

    private static class Channel {
        boolean active;
        boolean pending;
        long sinceMs;

        void reset() {
            active = false;
            pending = false;
            sinceMs = 0;
        }
    }

    private final AlertRepository alertRepository;
    private final StationProperties props;
    private final Channel[] channels = {new Channel(), new Channel(), new Channel(), new Channel()};

    private int badSamples = 0;
    private int activeMask = 0;

    public AlertEngineService(AlertRepository alertRepository, StationProperties props) {
        this.alertRepository = alertRepository;
        this.props = props;
    }

    public synchronized int evaluate(double temp, double humidity, boolean valid, DeviceConfig config, long nowMs) {
        DeviceConfig.ProSettings pro = config.getPro();
        if (!pro.isAlertsEnabled()) {
            resetEngineState();
            return 0;
        }

        if (valid) {
            badSamples = 0;
        } else if (badSamples < 255) {
            badSamples++;
        }

        boolean[] qualify = {
                valid && temp >= pro.getTemperatureHigh(),
                valid && humidity <= pro.getHumidityLow(),
                valid && humidity >= pro.getHumidityHigh(),
                badSamples >= 3
        };
        boolean[] recover = {
                valid && temp <= pro.getTemperatureHigh() - 1.0,
                valid && humidity >= pro.getHumidityLow() + 3.0,
                valid && humidity <= pro.getHumidityHigh() - 3.0,
                valid
        };

        long holdMs = pro.getHoldSeconds() * 1000L;
        int mask = 0;
        for (int i = 0; i < 4; i++) {
            Channel ch = channels[i];
            if (ch.active) {
                if (recover[i]) ch.reset();
            } else if (qualify[i]) {
                if (!ch.pending) {
                    ch.pending = true;
                    ch.sinceMs = nowMs;
                }
                if (nowMs - ch.sinceMs >= holdMs) {
                    ch.active = true;
                    ch.pending = false;
                }
            } else {
                ch.pending = false;
            }
            if (ch.active) {
                mask |= (1 << i);
            }
        }
        return mask;
    }

    public synchronized int recordEvaluation(double temp, double humidity, boolean valid,
                                           DeviceConfig config, long epochSeconds, long uptimeMs) {
        int nextMask = evaluate(temp, humidity, valid, config, uptimeMs);
        if (nextMask != activeMask) {
            int reason = config.getPro().isAlertsEnabled() ? 0 : 1;
            AlertEvent event = new AlertEvent(epochSeconds, uptimeMs / 1000L, nextMask, activeMask, reason);
            alertRepository.append(event, props.getAlertEventCapacity());
            activeMask = nextMask;
        }
        return activeMask;
    }

    public synchronized void resetEngineState() {
        for (Channel ch : channels) ch.reset();
        badSamples = 0;
    }

    public synchronized int getActiveMask() {
        return activeMask;
    }

    public Map<String, Object> getAlertsPayload() {
        List<AlertEvent> events = alertRepository.findRecentDesc();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("active", activeMask);
        body.put("volatile", false);
        body.put("events", events);
        return body;
    }
}
