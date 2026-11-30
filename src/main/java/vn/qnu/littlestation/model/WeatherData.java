package vn.qnu.littlestation.model;

import java.util.List;

public record WeatherData(
        boolean valid,
        boolean lastAttemptOk,
        long receivedEpochMs,
        long observedAt,
        double temperature,
        int humidity,
        int code,
        boolean day,
        List<HourWeather> hours
) {
    public record HourWeather(long at, double temperature, int code, Integer rain, boolean day) {}

    public static WeatherData empty() {
        return new WeatherData(false, false, 0, 0, Double.NaN, -1, -1, true, List.of());
    }
}
