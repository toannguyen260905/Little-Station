package vn.qnu.littlestation.dto;

/**
 * Optional HTTP ingestion payload allowing a physical ESP32-S3 Little Station node
 * to push live DHT11 &amp; GPIO7 flame telemetry into the Spring Boot server.
 */
public record TelemetryIngestRequest(
        Double temperature,
        Double humidity,
        Boolean flameActive,
        Boolean flamePulse,
        String ip,
        String ssid,
        Integer rssi
) {
}
