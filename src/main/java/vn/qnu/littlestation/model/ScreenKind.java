package vn.qnu.littlestation.model;

public enum ScreenKind {
    CALENDAR(0),
    CLOCK_SECONDS(1),
    WEATHER_NOW(2),
    FORECAST(3),
    ENVIRONMENT(4),
    DEVICE_STATUS(5),
    CUSTOM_TEXT(6),
    SENSOR_STATS(7),
    ALERT_STATUS(8),
    NETWORK_IP(9);

    private final int code;

    ScreenKind(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ScreenKind fromCode(int code) {
        for (ScreenKind kind : values()) {
            if (kind.code == code) {
                return kind;
            }
        }
        return null;
    }
}
