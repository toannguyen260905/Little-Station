package vn.qnu.littlestation.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.dto.WifiConnectRequest;
import vn.qnu.littlestation.exception.ApiException;
import vn.qnu.littlestation.repository.ConfigRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WifiService {

    private final ConfigRepository configRepository;
    private final StationProperties props;

    private volatile String currentSsid;
    private volatile String currentIp;
    private volatile int currentRssi = -54;
    private volatile boolean connected = true;
    private volatile boolean apActive = false;
    private volatile long scanStartedAtMs = 0L;

    public WifiService(ConfigRepository configRepository, StationProperties props) {
        this.configRepository = configRepository;
        this.props = props;
        this.currentSsid = configRepository.findWifiSsid()
                .filter(s -> !s.isBlank())
                .orElse(props.getDefaultSsid());
        this.currentIp = props.getDefaultIp();
    }

    public synchronized void updateWifi(WifiConnectRequest request) {
        if (request == null
                || !ConfigService.isSafeText(request.ssid(), 32, false)
                || request.ssid().isEmpty()
                || !ConfigService.isSafeText(request.password() == null ? "" : request.password(), 63, false)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Check Wi-Fi name and password (8–63 characters, or blank).");
        }
        String pwd = request.password() == null ? "" : request.password();
        if (!pwd.isEmpty() && pwd.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Check Wi-Fi name and password (8–63 characters, or blank).");
        }
        // Store only the SSID; never log or return Wi-Fi credentials.
        configRepository.saveWifiSsid(request.ssid());
        this.currentSsid = request.ssid();
        this.connected = true;
        this.apActive = false;
    }

    public void updateFromTelemetry(String ssid, String ip, Integer rssi) {
        if (ssid != null && !ssid.isBlank()) this.currentSsid = ssid;
        if (ip != null && !ip.isBlank()) this.currentIp = ip;
        if (rssi != null) this.currentRssi = rssi;
        this.connected = true;
    }

    public synchronized Map<String, Object> startScan() {
        this.scanStartedAtMs = System.currentTimeMillis();
        return Map.of("scanning", true);
    }

    public Map<String, Object> readScanResult() {
        if (scanStartedAtMs == 0L) {
            throw new ApiException(HttpStatus.CONFLICT, "Start a new Wi-Fi scan.");
        }
        boolean stillScanning = (System.currentTimeMillis() - scanStartedAtMs) < 500L;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("scanning", stillScanning);
        if (stillScanning) {
            body.put("networks", List.of());
            return body;
        }
        List<Map<String, Object>> networks = List.of(
                Map.of("ssid", currentSsid, "rssi", currentRssi, "open", false),
                Map.of("ssid", "QNU-CNTT-2.4G", "rssi", -61, "open", false),
                Map.of("ssid", "TMA-BinhDinh-Guest", "rssi", -72, "open", true),
                Map.of("ssid", "Home-IoT-2.4G", "rssi", -78, "open", false)
        );
        body.put("networks", networks);
        return body;
    }

    public boolean isConnected() { return connected; }
    public String getCurrentSsid() { return currentSsid; }
    public String getCurrentIp() { return currentIp; }
    public int getCurrentRssi() { return currentRssi; }
    public boolean isApActive() { return apActive; }
    public String getApIp() { return props.getApIp(); }
}
