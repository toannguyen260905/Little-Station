package vn.qnu.littlestation.service;

import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.HistorySample;
import vn.qnu.littlestation.repository.HistoryRepository;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class HistoryService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter CSV_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss+07:00");

    private final HistoryRepository repository;
    private final StationProperties props;

    private long lastSampleUptimeMs = -60_000L;
    private int cachedCount = 0;
    private long validReadings = 0;
    private double runningTempMin = Double.NaN;
    private double runningTempMax = Double.NaN;
    private double runningHumMin = Double.NaN;
    private double runningHumMax = Double.NaN;

    public HistoryService(HistoryRepository repository, StationProperties props) {
        this.repository = repository;
        this.props = props;
        this.cachedCount = repository.count();
    }

    public synchronized void recordReading(double temp, double humidity, boolean valid,
                                           long epochSeconds, long uptimeMs) {
        if (valid) {
            if (validReadings == 0) {
                runningTempMin = runningTempMax = temp;
                runningHumMin = runningHumMax = humidity;
            } else {
                runningTempMin = Math.min(runningTempMin, temp);
                runningTempMax = Math.max(runningTempMax, temp);
                runningHumMin = Math.min(runningHumMin, humidity);
                runningHumMax = Math.max(runningHumMax, humidity);
            }
            validReadings++;
        }

        if (cachedCount == 0 || (uptimeMs - lastSampleUptimeMs) >= 60_000L) {
            HistorySample sample = new HistorySample(
                    epochSeconds,
                    uptimeMs / 1000L,
                    valid ? temp : null,
                    valid ? humidity : null
            );
            repository.append(sample, props.getHistoryCapacity());
            cachedCount = Math.min(props.getHistoryCapacity(), cachedCount + 1);
            lastSampleUptimeMs = uptimeMs;
        }
    }

    public Map<String, Object> buildHistoryResponse(int minutes) {
        int safeMinutes = (minutes == 60 || minutes == 360 || minutes == 1440) ? minutes : 360;
        List<HistorySample> samples = repository.findAllOrdered();
        int count = samples.size();

        int first = 0;
        if (count > 0) {
            long latestEpoch = samples.get(count - 1).epoch();
            long windowSec = safeMinutes * 60L;
            while (first < count && (latestEpoch - samples.get(first).epoch()) > windowSec) {
                first++;
            }
        }

        double tMin = Double.NaN, tMax = Double.NaN, hMin = Double.NaN, hMax = Double.NaN;
        double tSum = 0, hSum = 0;
        int valid = 0;
        for (int i = first; i < count; i++) {
            HistorySample s = samples.get(i);
            if (s.isValid()) {
                if (valid == 0) {
                    tMin = tMax = s.temperature();
                    hMin = hMax = s.humidity();
                } else {
                    tMin = Math.min(tMin, s.temperature());
                    tMax = Math.max(tMax, s.temperature());
                    hMin = Math.min(hMin, s.humidity());
                    hMax = Math.max(hMax, s.humidity());
                }
                tSum += s.temperature();
                hSum += s.humidity();
                valid++;
            }
        }

        List<List<Object>> points = new ArrayList<>();
        int rangeCount = count - first;
        int stride = Math.max(1, (int) Math.ceil(rangeCount / 360.0));
        for (int start = first; start < count; start += stride) {
            int end = Math.min(start + stride, count);
            boolean good = true;
            double tAcc = 0, hAcc = 0;
            for (int i = start; i < end; i++) {
                HistorySample s = samples.get(i);
                if (!s.isValid()) {
                    good = false;
                } else {
                    tAcc += s.temperature();
                    hAcc += s.humidity();
                }
            }
            HistorySample tail = samples.get(end - 1);
            List<Object> pt = new ArrayList<>(4);
            pt.add(tail.epoch());
            pt.add(tail.uptime());
            if (good) {
                pt.add(round2(tAcc / (end - start)));
                pt.add(round2(hAcc / (end - start)));
            } else {
                pt.add(null);
                pt.add(null);
            }
            points.add(pt);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("capacity", props.getHistoryCapacity());
        body.put("stored", count);
        body.put("intervalSeconds", 60);
        body.put("volatile", false);
        body.put("points", points);
        body.put("samplesInRange", rangeCount);
        body.put("validSamples", valid);

        if (valid > 0) {
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("tempMin", round2(tMin));
            stats.put("tempMax", round2(tMax));
            stats.put("tempAvg", round2(tSum / valid));
            stats.put("humMin", round2(hMin));
            stats.put("humMax", round2(hMax));
            stats.put("humAvg", round2(hSum / valid));
            body.put("stats", stats);
        }
        return body;
    }

    public String exportCsv() {
        List<HistorySample> samples = repository.findAllOrdered();
        StringBuilder sb = new StringBuilder("timestamp_vietnam,uptime_seconds,temperature_c,humidity_pct\r\n");
        for (HistorySample s : samples) {
            String date = s.epoch() > 0
                    ? Instant.ofEpochSecond(s.epoch()).atZone(VIETNAM_ZONE).format(CSV_FMT)
                    : "unsynced";
            if (s.isValid()) {
                sb.append(String.format(Locale.US, "%s,%d,%.2f,%.2f\r\n",
                        date, s.uptime(), s.temperature(), s.humidity()));
            } else {
                sb.append(String.format(Locale.US, "%s,%d,,\r\n", date, s.uptime()));
            }
        }
        return sb.toString();
    }

    public synchronized int getStoredCount() { return cachedCount; }
    public synchronized long getValidReadings() { return validReadings; }
    public synchronized double getRunningTempMin() { return runningTempMin; }
    public synchronized double getRunningTempMax() { return runningTempMax; }
    public synchronized double getRunningHumMin() { return runningHumMin; }
    public synchronized double getRunningHumMax() { return runningHumMax; }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
