package vn.qnu.littlestation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "station")
public class StationProperties {

    private boolean simulationEnabled = true;
    private boolean weatherLiveFetch = true;
    private String defaultSsid = "LittleStation-WiFi";
    private String defaultIp = "127.0.0.1";
    private String apIp = "192.168.4.1";
    private double defaultLatitude = 13.7564;
    private double defaultLongitude = 109.2122;
    private String defaultLocation = "Quy Nhon Nam, Gia Lai";
    private int flameGpioPin = 7;
    private long fireAlertDurationMs = 5000L;
    private int historyCapacity = 1440;
    private int alertEventCapacity = 32;

    public boolean isSimulationEnabled() { return simulationEnabled; }
    public void setSimulationEnabled(boolean simulationEnabled) { this.simulationEnabled = simulationEnabled; }

    public boolean isWeatherLiveFetch() { return weatherLiveFetch; }
    public void setWeatherLiveFetch(boolean weatherLiveFetch) { this.weatherLiveFetch = weatherLiveFetch; }

    public String getDefaultSsid() { return defaultSsid; }
    public void setDefaultSsid(String defaultSsid) { this.defaultSsid = defaultSsid; }

    public String getDefaultIp() { return defaultIp; }
    public void setDefaultIp(String defaultIp) { this.defaultIp = defaultIp; }

    public String getApIp() { return apIp; }
    public void setApIp(String apIp) { this.apIp = apIp; }

    public double getDefaultLatitude() { return defaultLatitude; }
    public void setDefaultLatitude(double defaultLatitude) { this.defaultLatitude = defaultLatitude; }

    public double getDefaultLongitude() { return defaultLongitude; }
    public void setDefaultLongitude(double defaultLongitude) { this.defaultLongitude = defaultLongitude; }

    public String getDefaultLocation() { return defaultLocation; }
    public void setDefaultLocation(String defaultLocation) { this.defaultLocation = defaultLocation; }

    public int getFlameGpioPin() { return flameGpioPin; }
    public void setFlameGpioPin(int flameGpioPin) { this.flameGpioPin = flameGpioPin; }

    public long getFireAlertDurationMs() { return fireAlertDurationMs; }
    public void setFireAlertDurationMs(long fireAlertDurationMs) { this.fireAlertDurationMs = fireAlertDurationMs; }

    public int getHistoryCapacity() { return historyCapacity; }
    public void setHistoryCapacity(int historyCapacity) { this.historyCapacity = historyCapacity; }

    public int getAlertEventCapacity() { return alertEventCapacity; }
    public void setAlertEventCapacity(int alertEventCapacity) { this.alertEventCapacity = alertEventCapacity; }
}
