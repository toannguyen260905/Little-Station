package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.qnu.littlestation.dto.WifiConnectRequest;
import vn.qnu.littlestation.service.WifiService;

import java.util.Map;

@RestController
@RequestMapping("/api/wifi")
public class WifiController {

    private final WifiService wifiService;

    public WifiController(WifiService wifiService) {
        this.wifiService = wifiService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> connectWifi(@RequestBody WifiConnectRequest request) {
        wifiService.updateWifi(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("ok", true));
    }

    @PostMapping("/scan")
    public ResponseEntity<Map<String, Object>> startScan() {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .cacheControl(CacheControl.noStore())
                .body(wifiService.startScan());
    }

    @GetMapping("/scan")
    public ResponseEntity<Map<String, Object>> getScanResults() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(wifiService.readScanResult());
    }
}
