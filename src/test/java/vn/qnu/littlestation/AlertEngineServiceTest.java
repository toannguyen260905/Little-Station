package vn.qnu.littlestation;

import org.junit.jupiter.api.Test;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.service.AlertEngineService;

import static org.assertj.core.api.Assertions.assertThat;

class AlertEngineServiceTest {

    @Test
    void matchesFirmwareHoldHysteresisSensorFaultAndDisableRules() {
        DeviceConfig config = DeviceConfig.createDefault("Quy Nhon Nam, Gia Lai", 13.7564, 109.2122);
        config.getPro().setHoldSeconds(3);
        config.getPro().setTemperatureHigh(35.0);
        config.getPro().setHumidityLow(30.0);
        config.getPro().setHumidityHigh(80.0);

        AlertEngineService engine = new AlertEngineService(null, new StationProperties());

        // High temp must hold for full 3000 ms, then recover only at <= 34.0 C (1 C hysteresis)
        assertThat(engine.evaluate(36.0, 60.0, true, config, 0)).isEqualTo(0);
        assertThat(engine.evaluate(36.0, 60.0, true, config, 2999)).isEqualTo(0);
        assertThat(engine.evaluate(36.0, 60.0, true, config, 3000)).isEqualTo(AlertEngineService.BIT_HIGH_TEMP);
        assertThat(engine.evaluate(34.5, 60.0, true, config, 4000)).isEqualTo(AlertEngineService.BIT_HIGH_TEMP);
        assertThat(engine.evaluate(34.0, 60.0, true, config, 5000)).isEqualTo(0);

        // High humidity recovers only at <= 77% (3% RH hysteresis)
        engine.resetEngineState();
        engine.evaluate(30.0, 85.0, true, config, 0);
        assertThat(engine.evaluate(30.0, 85.0, true, config, 3000)).isEqualTo(AlertEngineService.BIT_HIGH_HUM);
        assertThat(engine.evaluate(30.0, 78.0, true, config, 4000)).isEqualTo(AlertEngineService.BIT_HIGH_HUM);
        assertThat(engine.evaluate(30.0, 77.0, true, config, 5000)).isEqualTo(0);

        // Sensor fault after 3 consecutive invalid reads + hold time, clears on valid read
        engine.resetEngineState();
        engine.evaluate(Double.NaN, Double.NaN, false, config, 0);
        engine.evaluate(Double.NaN, Double.NaN, false, config, 1000);
        engine.evaluate(Double.NaN, Double.NaN, false, config, 2000);
        assertThat(engine.evaluate(Double.NaN, Double.NaN, false, config, 5000)).isEqualTo(AlertEngineService.BIT_SENSOR_FAULT);
        assertThat(engine.evaluate(30.0, 60.0, true, config, 6000)).isEqualTo(0);

        // Disabling alerts clears everything immediately
        config.getPro().setAlertsEnabled(false);
        assertThat(engine.evaluate(60.0, 99.0, true, config, 7000)).isEqualTo(0);
    }
}
