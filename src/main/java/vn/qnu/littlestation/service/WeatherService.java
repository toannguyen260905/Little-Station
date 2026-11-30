package vn.qnu.littlestation.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import vn.qnu.littlestation.config.StationProperties;
import vn.qnu.littlestation.model.WeatherData;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class WeatherService {

    private static final Logger log = LoggerFactory.getLogger(WeatherService.class);
    private static final String QUERY_TAIL =
            "&current=temperature_2m,relative_humidity_2m,weather_code,is_day"
                    + "&hourly=temperature_2m,precipitation_probability,weather_code,is_day"
                    + "&forecast_days=2&timeformat=unixtime&timezone=Asia%2FHo_Chi_Minh";

    private final StationProperties props;
    private final ObjectMapper mapper;
    private final HttpClient httpClient;

    private volatile WeatherData current = WeatherData.empty();
    private volatile double configuredLat;
    private volatile double configuredLon;
    private volatile int configuredMinutes = 15;
    private volatile long lastFetchEpochMs = 0L;

    public WeatherService(StationProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.configuredLat = props.getDefaultLatitude();
        this.configuredLon = props.getDefaultLongitude();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build();
    }

    public synchronized void configure(double lat, double lon, int minutes) {
        boolean coordsChanged = Double.compare(this.configuredLat, lat) != 0
                || Double.compare(this.configuredLon, lon) != 0;
        this.configuredLat = lat;
        this.configuredLon = lon;
        this.configuredMinutes = minutes;
        if (coordsChanged) {
            this.current = WeatherData.empty();
            this.lastFetchEpochMs = 0L;
        }
    }

    public WeatherData getCurrent() {
        return current;
    }

    public boolean isStale() {
        WeatherData w = this.current;
        if (!w.valid()) return false;
        long nowMs = System.currentTimeMillis();
        long nowSec = Instant.now().getEpochSecond();
        return !w.lastAttemptOk()
                || (nowMs - w.receivedEpochMs()) > 30L * 60 * 1000
                || (nowSec - w.observedAt()) > 7200;
    }

    public void refreshIfDue(boolean force) {
        long nowMs = System.currentTimeMillis();
        long intervalMs = current.valid() ? configuredMinutes * 60_000L : 60_000L;
        if (!force && lastFetchEpochMs > 0 && (nowMs - lastFetchEpochMs) < intervalMs) {
            return;
        }
        lastFetchEpochMs = nowMs;

        if (!props.isWeatherLiveFetch()) {
            this.current = buildFallbackWeather(nowMs);
            return;
        }

        try {
            String url = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f%s",
                    configuredLat, configuredLon, QUERY_TAIL);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                WeatherData parsed = parseOpenMeteo(response.body(), nowMs);
                if (parsed.valid()) {
                    this.current = parsed;
                    log.debug("Weather updated from Open-Meteo: {} C, RH {}%", parsed.temperature(), parsed.humidity());
                    return;
                }
            }
            markLastAttemptFailed(nowMs);
        } catch (Exception ex) {
            log.debug("Open-Meteo fetch failed, keeping cache/fallback: {}", ex.getMessage());
            markLastAttemptFailed(nowMs);
        }
    }

    private void markLastAttemptFailed(long nowMs) {
        if (current.valid()) {
            this.current = new WeatherData(
                    true, false, current.receivedEpochMs(), current.observedAt(),
                    current.temperature(), current.humidity(), current.code(), current.day(), current.hours()
            );
        } else {
            this.current = buildFallbackWeather(nowMs);
        }
    }

    private WeatherData parseOpenMeteo(String json, long nowMs) throws Exception {
        JsonNode root = mapper.readTree(json);
        JsonNode cur = root.path("current");
        JsonNode hourly = root.path("hourly");
        if (cur.path("time").isMissingNode() || cur.path("temperature_2m").isMissingNode()
                || cur.path("weather_code").isMissingNode() || cur.path("relative_humidity_2m").isMissingNode()) {
            return WeatherData.empty();
        }
        long observedAt = cur.path("time").asLong();
        double temp = cur.path("temperature_2m").asDouble();
        int hum = cur.path("relative_humidity_2m").asInt();
        int code = cur.path("weather_code").asInt();
        boolean isDay = cur.path("is_day").asInt(1) == 1;

        JsonNode times = hourly.path("time");
        JsonNode temps = hourly.path("temperature_2m");
        JsonNode codes = hourly.path("weather_code");
        JsonNode rains = hourly.path("precipitation_probability");
        JsonNode days = hourly.path("is_day");

        List<WeatherData.HourWeather> hours = new ArrayList<>();
        for (int i = 0; i < times.size() && hours.size() < 48; i++) {
            if (times.get(i).isNull() || temps.get(i).isNull() || codes.get(i).isNull()) continue;
            Integer rain = (rains.isArray() && i < rains.size() && !rains.get(i).isNull())
                    ? rains.get(i).asInt() : null;
            boolean hDay = !(days.isArray() && i < days.size()) || days.get(i).asInt(1) == 1;
            hours.add(new WeatherData.HourWeather(
                    times.get(i).asLong(),
                    temps.get(i).asDouble(),
                    codes.get(i).asInt(),
                    rain,
                    hDay
            ));
        }

        boolean valid = Double.isFinite(temp) && hours.size() >= 6 && observedAt > 1704067200L;
        return new WeatherData(valid, true, nowMs, observedAt, temp, hum, code, isDay, List.copyOf(hours));
    }

    private WeatherData buildFallbackWeather(long nowMs) {
        long nowSec = Instant.now().getEpochSecond();
        long baseHour = (nowSec / 3600) * 3600;
        List<WeatherData.HourWeather> hours = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            double t = 28.4 + Math.sin(i * 0.5) * 1.8;
            hours.add(new WeatherData.HourWeather(baseHour + i * 3600L, Math.round(t * 10.0) / 10.0, i % 4 == 0 ? 61 : 2, (i * 10) % 45, true));
        }
        return new WeatherData(true, false, nowMs, nowSec, 28.6, 74, 2, true, List.copyOf(hours));
    }

    public static int weatherIconCode(int wmoCode, boolean day) {
        if (wmoCode == 0) return day ? 1 : 7;
        if (wmoCode >= 1 && wmoCode <= 3) return 2;
        if (wmoCode == 45 || wmoCode == 48) return 5;
        if ((wmoCode >= 71 && wmoCode <= 77) || wmoCode == 85 || wmoCode == 86) return 6;
        if (wmoCode >= 95) return 4;
        if ((wmoCode >= 51 && wmoCode <= 67) || (wmoCode >= 80 && wmoCode <= 82)) return 3;
        return 2;
    }

    public static String weatherGlyph(int wmoCode, boolean day) {
        return switch (weatherIconCode(wmoCode, day)) {
            case 1 -> "☀";
            case 2 -> "☁";
            case 3 -> "☂";
            case 4 -> "ϟ";
            case 5 -> "≋";
            case 6 -> "❄";
            case 7 -> "☾";
            default -> " ";
        };
    }

    public static String weatherLabel(int wmoCode, boolean day) {
        return switch (weatherIconCode(wmoCode, day)) {
            case 1 -> "Sun";
            case 2 -> "Cloud";
            case 3 -> "Rain";
            case 4 -> "Storm";
            case 5 -> "Fog";
            case 6 -> "Snow";
            case 7 -> "Clear";
            default -> "--";
        };
    }
}
