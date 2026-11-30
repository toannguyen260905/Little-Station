package vn.qnu.littlestation.service;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.model.FireSnapshot;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Priority digital flame detector state machine (5-second alert hold,
 * 250 ms inactive rearm debounce) with realtime Server-Sent Events (SSE) push.
 */
@Service
public class FlameAlertService {

    private static final long REARM_DEBOUNCE_MS = 250L;

    private final StationProperties props;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    private boolean armed = true;
    private boolean clearing = false;
    private boolean active = false;
    private boolean hasEvent = false;
    private boolean test = false;
    private long clearSinceMs = 0L;
    private long startedAtMs = 0L;
    private long sequence = 0L;

    public FlameAlertService(StationProperties props) {
        this.props = props;
    }

    public synchronized void updateSensorInput(boolean signal, boolean pulse, DeviceConfig config, long nowMs) {
        boolean enabled = config.getPro().isFlameEnabled();
        boolean prevActive = this.active;
        long prevSeq = this.sequence;

        this.active = enabled && signal;
        if (!enabled) {
            this.armed = true;
            this.clearing = false;
        } else {
            if (armed && (signal || pulse)) {
                triggerInternal(nowMs, false);
                armed = false;
            }
            if (!signal) {
                if (!clearing) {
                    clearing = true;
                    clearSinceMs = nowMs;
                }
                if (nowMs - clearSinceMs >= REARM_DEBOUNCE_MS) {
                    armed = true;
                }
            } else {
                clearing = false;
            }
        }

        if (this.sequence != prevSeq || this.active != prevActive) {
            broadcast(getSnapshot(config, nowMs));
        }
    }

    public synchronized FireSnapshot triggerTest(DeviceConfig config, long nowMs) {
        triggerInternal(nowMs, !this.active);
        FireSnapshot snapshot = getSnapshot(config, nowMs);
        broadcast(snapshot);
        return snapshot;
    }

    private void triggerInternal(long nowMs, boolean isTest) {
        this.startedAtMs = nowMs;
        this.hasEvent = true;
        this.test = isTest;
        this.sequence++;
    }

    public synchronized long remainingMs(long nowMs) {
        long duration = props.getFireAlertDurationMs();
        if (hasEvent && (nowMs - startedAtMs) < duration) {
            return duration - (nowMs - startedAtMs);
        }
        return 0L;
    }

    public synchronized FireSnapshot getSnapshot(DeviceConfig config, long nowMs) {
        DeviceConfig.ProSettings pro = config.getPro();
        return new FireSnapshot(
                pro.isFlameEnabled(),
                pro.isFlameActiveLow(),
                active,
                sequence,
                remainingMs(nowMs),
                test ? "test" : "sensor",
                props.getFlameGpioPin()
        );
    }

    public SseEmitter registerClient(DeviceConfig config, long nowMs) {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> emitters.remove(emitter));
        try {
            emitter.send(SseEmitter.event()
                    .name("fire")
                    .reconnectTime(1000L)
                    .data(getSnapshot(config, nowMs)));
        } catch (IOException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public void sendHeartbeat() {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().comment("heartbeat"));
            } catch (IOException ex) {
                emitters.remove(emitter);
            }
        }
    }

    public void broadcast(FireSnapshot snapshot) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("fire").data(snapshot));
            } catch (IOException ex) {
                emitters.remove(emitter);
            }
        }
    }
}
