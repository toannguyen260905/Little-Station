package vn.qnu.littlestation.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StationScheduler {

    private final StationService stationService;
    private final WeatherService weatherService;
    private final FlameAlertService flameAlertService;

    public StationScheduler(
            StationService stationService,
            WeatherService weatherService,
            FlameAlertService flameAlertService
    ) {
        this.stationService = stationService;
        this.weatherService = weatherService;
        this.flameAlertService = flameAlertService;
    }

    @Scheduled(fixedDelay = 3000L, initialDelay = 3000L)
    public void pollEnvironmentAndRotation() {
        stationService.runSimulatedTick();
    }

    @Scheduled(fixedDelay = 60_000L, initialDelay = 60_000L)
    public void refreshWeatherSchedule() {
        weatherService.refreshIfDue(false);
    }

    @Scheduled(fixedDelay = 10_000L, initialDelay = 10_000L)
    public void sendFlameStreamHeartbeats() {
        flameAlertService.sendHeartbeat();
    }
}
