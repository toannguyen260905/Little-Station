package vn.qnu.littlestation.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class DeviceConfig {

    public static final int MAX_SCREENS = 16;

    private int schema = 1;
    private long revision = 1;
    private String name = "My environment station";
    private String location = "Quy Nhon Nam, Gia Lai";
    private double latitude = 13.7564;
    private double longitude = 109.2122;
    private int weatherMinutes = 15;
    private boolean backlight = true;
    private int autoSeconds = 0;
    private int homeSeconds = 0;
    private ProSettings pro = new ProSettings();
    private List<ScreenConfig> screens = new ArrayList<>();

    public static DeviceConfig createDefault(String location, double lat, double lon) {
        DeviceConfig c = new DeviceConfig();
        c.location = location;
        c.latitude = lat;
        c.longitude = lon;
        c.screens = new ArrayList<>();
        c.screens.add(new ScreenConfig(ScreenKind.CALENDAR.code(), 1, true, "Vietnamese calendar", "", ""));
        c.screens.add(new ScreenConfig(ScreenKind.WEATHER_NOW.code(), 1, true, "Current weather", "", ""));
        for (int h = 1; h <= 6; h++) {
            c.screens.add(new ScreenConfig(ScreenKind.FORECAST.code(), h, true, "Forecast hour +" + h, "", ""));
        }
        c.screens.add(new ScreenConfig(ScreenKind.ENVIRONMENT.code(), 1, true, "Indoor environment", "", ""));
        c.screens.add(new ScreenConfig(ScreenKind.DEVICE_STATUS.code(), 1, true, "Device status", "", ""));
        c.screens.add(new ScreenConfig(ScreenKind.NETWORK_IP.code(), 1, true, "Current IP address", "", ""));
        return c;
    }

    public int getSchema() { return schema; }
    public void setSchema(int schema) { this.schema = schema; }

    public long getRevision() { return revision; }
    public void setRevision(long revision) { this.revision = revision; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public int getWeatherMinutes() { return weatherMinutes; }
    public void setWeatherMinutes(int weatherMinutes) { this.weatherMinutes = weatherMinutes; }

    public boolean isBacklight() { return backlight; }
    public void setBacklight(boolean backlight) { this.backlight = backlight; }

    public int getAutoSeconds() { return autoSeconds; }
    public void setAutoSeconds(int autoSeconds) { this.autoSeconds = autoSeconds; }

    public int getHomeSeconds() { return homeSeconds; }
    public void setHomeSeconds(int homeSeconds) { this.homeSeconds = homeSeconds; }

    public ProSettings getPro() { return pro; }
    public void setPro(ProSettings pro) { this.pro = pro != null ? pro : new ProSettings(); }

    public List<ScreenConfig> getScreens() { return screens; }
    public void setScreens(List<ScreenConfig> screens) { this.screens = screens != null ? screens : new ArrayList<>(); }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProSettings {
        private boolean alertsEnabled = true;
        private double temperatureHigh = 35.0;
        private double humidityLow = 30.0;
        private double humidityHigh = 80.0;
        private int holdSeconds = 30;
        private boolean nightEnabled = false;
        private int nightStart = 22 * 60;
        private int nightEnd = 6 * 60;
        private boolean flameEnabled = true;
        private boolean flameActiveLow = true;

        public boolean isAlertsEnabled() { return alertsEnabled; }
        public void setAlertsEnabled(boolean alertsEnabled) { this.alertsEnabled = alertsEnabled; }

        public double getTemperatureHigh() { return temperatureHigh; }
        public void setTemperatureHigh(double temperatureHigh) { this.temperatureHigh = temperatureHigh; }

        public double getHumidityLow() { return humidityLow; }
        public void setHumidityLow(double humidityLow) { this.humidityLow = humidityLow; }

        public double getHumidityHigh() { return humidityHigh; }
        public void setHumidityHigh(double humidityHigh) { this.humidityHigh = humidityHigh; }

        public int getHoldSeconds() { return holdSeconds; }
        public void setHoldSeconds(int holdSeconds) { this.holdSeconds = holdSeconds; }

        public boolean isNightEnabled() { return nightEnabled; }
        public void setNightEnabled(boolean nightEnabled) { this.nightEnabled = nightEnabled; }

        public int getNightStart() { return nightStart; }
        public void setNightStart(int nightStart) { this.nightStart = nightStart; }

        public int getNightEnd() { return nightEnd; }
        public void setNightEnd(int nightEnd) { this.nightEnd = nightEnd; }

        public boolean isFlameEnabled() { return flameEnabled; }
        public void setFlameEnabled(boolean flameEnabled) { this.flameEnabled = flameEnabled; }

        public boolean isFlameActiveLow() { return flameActiveLow; }
        public void setFlameActiveLow(boolean flameActiveLow) { this.flameActiveLow = flameActiveLow; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ScreenConfig {
        private int kind = ScreenKind.CALENDAR.code();
        private int hour = 1;
        private boolean enabled = true;
        private String title = "";
        private String line1 = "";
        private String line2 = "";

        public ScreenConfig() {}

        public ScreenConfig(int kind, int hour, boolean enabled, String title, String line1, String line2) {
            this.kind = kind;
            this.hour = hour;
            this.enabled = enabled;
            this.title = title;
            this.line1 = line1;
            this.line2 = line2;
        }

        public int getKind() { return kind; }
        public void setKind(int kind) { this.kind = kind; }

        public int getHour() { return hour; }
        public void setHour(int hour) { this.hour = hour; }

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title != null ? title : ""; }

        public String getLine1() { return line1; }
        public void setLine1(String line1) { this.line1 = line1 != null ? line1 : ""; }

        public String getLine2() { return line2; }
        public void setLine2(String line2) { this.line2 = line2 != null ? line2 : ""; }
    }
}
