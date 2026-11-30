package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.qnu.littlestation.service.AlertEngineService;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AlertController {

    private final AlertEngineService alertEngineService;

    public AlertController(AlertEngineService alertEngineService) {
        this.alertEngineService = alertEngineService;
    }

    @GetMapping("/alerts")
    public ResponseEntity<Map<String, Object>> getAlerts() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(alertEngineService.getAlertsPayload());
    }
}
