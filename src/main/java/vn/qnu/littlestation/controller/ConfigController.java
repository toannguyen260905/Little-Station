package vn.qnu.littlestation.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.qnu.littlestation.model.DeviceConfig;
import vn.qnu.littlestation.service.ConfigService;
import vn.qnu.littlestation.service.StationService;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ConfigController {

    private final ConfigService configService;
    private final StationService stationService;

    public ConfigController(ConfigService configService, StationService stationService) {
        this.configService = configService;
        this.stationService = stationService;
    }

    @GetMapping("/config")
    public ResponseEntity<DeviceConfig> getConfig() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(configService.getConfig());
    }

    @PostMapping("/config")
    public ResponseEntity<Map<String, Object>> saveConfig(@RequestBody DeviceConfig config) {
        DeviceConfig saved = stationService.saveConfig(config);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        body.put("config", saved);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    @GetMapping(value = "/backup", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> downloadBackup() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=tram-nho-config.json")
                .contentType(MediaType.APPLICATION_JSON)
                .body(configService.getConfigJson());
    }
}
