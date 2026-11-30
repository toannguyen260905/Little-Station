package vn.qnu.littlestation.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ConfigRepository {

    private static final int ROW_ID = 1;
    private final JdbcTemplate jdbc;

    public ConfigRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> findConfigJson() {
        List<String> rows = jdbc.query(
                "SELECT config_json FROM station_config WHERE id = ?",
                (rs, rowNum) -> rs.getString("config_json"),
                ROW_ID
        );
        return rows.stream().findFirst();
    }

    public Optional<String> findWifiSsid() {
        List<String> rows = jdbc.query(
                "SELECT wifi_ssid FROM station_config WHERE id = ?",
                (rs, rowNum) -> rs.getString("wifi_ssid"),
                ROW_ID
        );
        return rows.stream().findFirst();
    }

    public void saveConfig(long revision, String configJson, String defaultSsid) {
        int updated = jdbc.update(
                "UPDATE station_config SET revision = ?, config_json = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                revision, configJson, ROW_ID
        );
        if (updated == 0) {
            jdbc.update(
                    "INSERT INTO station_config(id, revision, config_json, wifi_ssid) VALUES (?, ?, ?, ?)",
                    ROW_ID, revision, configJson, defaultSsid != null ? defaultSsid : ""
            );
        }
    }

    public void saveWifiSsid(String ssid) {
        jdbc.update(
                "UPDATE station_config SET wifi_ssid = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
                ssid != null ? ssid : "", ROW_ID
        );
    }
}
