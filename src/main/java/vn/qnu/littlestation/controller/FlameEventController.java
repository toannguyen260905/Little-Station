package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.qnu.littlestation.model.FireSnapshot;
import vn.qnu.littlestation.service.ConfigService;
import vn.qnu.littlestation.service.FlameAlertService;

@RestController
public class FlameEventController {

    private final FlameAlertService flameAlertService;
    private final ConfigService configService;

    public FlameEventController(FlameAlertService flameAlertService, ConfigService configService) {
        this.flameAlertService = flameAlertService;
        this.configService = configService;
    }

    @GetMapping("/api/fire")
    public ResponseEntity<FireSnapshot> getFireStatus() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(flameAlertService.getSnapshot(configService.getConfig(), System.currentTimeMillis()));
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamFireEvents() {
        return flameAlertService.registerClient(configService.getConfig(), System.currentTimeMillis());
    }
}
