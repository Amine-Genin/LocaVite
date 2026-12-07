package ma.locavite.iot.service;

import ma.locavite.iot.repository.VehicleLocationRepository;
import ma.locavite.iot.repository.IotAlertRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.ZoneOffset;

@Component
public class IotRetentionScheduler {
    private final VehicleLocationRepository locations;
    private final IotAlertRepository alerts;

    public IotRetentionScheduler(VehicleLocationRepository locations, IotAlertRepository alerts) {
        this.locations = locations;
        this.alerts = alerts;
    }

    @Scheduled(cron = "${locavite.iot.retention-cron:0 30 3 * * *}")
    @Transactional
    public void deleteExpiredLocations() {
        Instant cutoff = Instant.now().atZone(ZoneOffset.UTC).minusMonths(6).toInstant();
        locations.deleteByCapturedAtBefore(cutoff);
        alerts.deleteByDetectedAtBefore(cutoff);
    }
}
