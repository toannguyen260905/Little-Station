package vn.qnu.littlestation.model;

public record HistorySample(long epoch, long uptime, Double temperature, Double humidity) {

    public boolean isValid() {
        return temperature != null && humidity != null
                && Double.isFinite(temperature) && Double.isFinite(humidity);
    }
}
