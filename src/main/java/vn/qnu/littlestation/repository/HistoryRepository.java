package vn.qnu.littlestation.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.qnu.littlestation.model.HistorySample;

import java.util.List;

@Repository
public class HistoryRepository {

    private final JdbcTemplate jdbc;

    public HistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void append(HistorySample sample, int maxCapacity) {
        jdbc.update(
                "INSERT INTO history_samples(epoch_seconds, uptime_seconds, temperature, humidity) VALUES (?, ?, ?, ?)",
                sample.epoch(),
                sample.uptime(),
                sample.isValid() ? sample.temperature() : null,
                sample.isValid() ? sample.humidity() : null
        );
        jdbc.update(
                "DELETE FROM history_samples WHERE id NOT IN (SELECT id FROM history_samples ORDER BY id DESC LIMIT ?)",
                maxCapacity
        );
    }

    public List<HistorySample> findAllOrdered() {
        return jdbc.query(
                "SELECT epoch_seconds, uptime_seconds, temperature, humidity FROM history_samples ORDER BY id ASC",
                (rs, rowNum) -> new HistorySample(
                        rs.getLong("epoch_seconds"),
                        rs.getLong("uptime_seconds"),
                        (Double) rs.getObject("temperature"),
                        (Double) rs.getObject("humidity")
                )
        );
    }

    public int count() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM history_samples", Integer.class);
        return n != null ? n : 0;
    }
}
