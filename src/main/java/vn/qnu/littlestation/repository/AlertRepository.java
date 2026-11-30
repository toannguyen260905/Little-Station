package vn.qnu.littlestation.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.qnu.littlestation.model.AlertEvent;

import java.util.List;

@Repository
public class AlertRepository {

    private final JdbcTemplate jdbc;

    public AlertRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void append(AlertEvent event, int maxCapacity) {
        jdbc.update(
                "INSERT INTO alert_events(epoch_seconds, uptime_seconds, mask, previous_mask, reason) VALUES (?, ?, ?, ?, ?)",
                event.epoch(),
                event.uptime(),
                event.mask(),
                event.previous(),
                event.reason()
        );
        jdbc.update(
                "DELETE FROM alert_events WHERE id NOT IN (SELECT id FROM alert_events ORDER BY id DESC LIMIT ?)",
                maxCapacity
        );
    }

    public List<AlertEvent> findRecentDesc() {
        return jdbc.query(
                "SELECT epoch_seconds, uptime_seconds, mask, previous_mask, reason FROM alert_events ORDER BY id DESC",
                (rs, rowNum) -> new AlertEvent(
                        rs.getLong("epoch_seconds"),
                        rs.getLong("uptime_seconds"),
                        rs.getInt("mask"),
                        rs.getInt("previous_mask"),
                        rs.getInt("reason")
                )
        );
    }
}
