package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.qnu.littlestation.dto.ActionRequest;
import vn.qnu.littlestation.dto.TelemetryIngestRequest;
import vn.qnu.littlestation.service.StationService;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class StationController {

    private final StationService stationService;

    public StationController(StationService stationService) {
        this.stationService = stationService;
    }

    @GetMapping("/state")
    public ResponseEntity<Map<String, Object>> getState() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(stationService.buildStateResponse());
    }

    @PostMapping("/action")
    public ResponseEntity<Map<String, Object>> performAction(@RequestBody ActionRequest request) {
        stationService.handleAction(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("ok", true));
    }

    @PostMapping("/telemetry")
    public ResponseEntity<Map<String, Object>> ingestTelemetry(@RequestBody TelemetryIngestRequest request) {
        stationService.ingestHardwareTelemetry(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("ok", true));
    }
}
