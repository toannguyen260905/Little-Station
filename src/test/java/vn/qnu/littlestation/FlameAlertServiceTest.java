package vn.qnu.littlestation;

import org.junit.jupiter.api.Test;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.model.FireSnapshot;
import vn.qnu.littlestation.service.FlameAlertService;

import static org.assertj.core.api.Assertions.assertThat;

class FlameAlertServiceTest {

    @Test
    void matchesFirmwareFiveSecondLatchRearmAndTestSource() {
        DeviceConfig config = DeviceConfig.createDefault("Quy Nhon Nam, Gia Lai", 13.7564, 109.2122);
        FlameAlertService flame = new FlameAlertService(new StationProperties());

        flame.updateSensorInput(true, true, config, 100);
        assertThat(flame.getSnapshot(config, 100).sequence()).isEqualTo(1);
        assertThat(flame.remainingMs(100)).isEqualTo(5000);
        assertThat(flame.remainingMs(5099)).isEqualTo(1);
        assertThat(flame.remainingMs(5100)).isEqualTo(0);

        // Continuous active signal does not retrigger popup
        flame.updateSensorInput(true, true, config, 6000);
        assertThat(flame.getSnapshot(config, 6000).sequence()).isEqualTo(1);

        // Inactive >= 250 ms rearms next detection
        flame.updateSensorInput(false, false, config, 6100);
        flame.updateSensorInput(false, false, config, 6350);
        flame.updateSensorInput(true, true, config, 6400);
        assertThat(flame.getSnapshot(config, 6400).sequence()).isEqualTo(2);

        // Test trigger marks source as "test" when sensor is inactive
        flame.updateSensorInput(false, false, config, 6800);
        FireSnapshot testSnap = flame.triggerTest(config, 7000);
        assertThat(testSnap.source()).isEqualTo("test");
        assertThat(testSnap.remainingMs()).isEqualTo(5000);
    }
}
