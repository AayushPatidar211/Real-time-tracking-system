package com.transport.scheduler;

import com.transport.config.AppProperties;
import com.transport.dto.response.TripStatusEvent;
import com.transport.entity.Trip;
import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import com.transport.repository.TripRepository;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrackingMonitor {

    private final TripRepository tripRepository;
    private final AppProperties appProperties;
    private final TripEventPublisher eventPublisher;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverActiveTripsOnStartup() {
        List<Trip> activeTrips = tripRepository.findAllByStatusWithDetails(TripStatus.ACTIVE);
        if (activeTrips.isEmpty()) {
            return;
        }
        log.info("Recovering {} active trip(s) after backend startup", activeTrips.size());
        Instant now = Instant.now();
        for (Trip trip : activeTrips) {
            // Require fresh GPS updates after server restart before marking tracking LIVE again
            TrackingStatus recomputed = computeFreshness(trip, now, true);
            if (trip.getTrackingStatus() != recomputed) {
                trip.setTrackingStatus(recomputed);
                tripRepository.save(trip);
            }
        }
    }

    @Scheduled(initialDelayString = "10000", fixedDelayString = "10000")
    @Transactional
    public void monitorTrackingFreshness() {
        List<Trip> activeTrips = tripRepository.findAllByStatusWithDetails(TripStatus.ACTIVE);
        if (activeTrips.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (Trip trip : activeTrips) {
            TrackingStatus previous = trip.getTrackingStatus();
            TrackingStatus current = computeFreshness(trip, now, false);
            if (previous != current) {
                trip.setTrackingStatus(current);
                tripRepository.save(trip);

                String msg = switch (current) {
                    case DELAYED -> "GPS updates delayed. Showing last known location; ETA is uncertain.";
                    case UNAVAILABLE -> "Live GPS tracking unavailable (>120s without update).";
                    case LIVE -> "Live GPS tracking active.";
                };

                eventPublisher.publishTrackingStatus(trip.getId(), TripStatusEvent.builder()
                        .tripId(trip.getId())
                        .status(TripStatus.ACTIVE)
                        .trackingStatus(current)
                        .message(msg)
                        .timestamp(now)
                        .build());

                if (current == TrackingStatus.UNAVAILABLE || previous == TrackingStatus.UNAVAILABLE) {
                    eventPublisher.notifySearchWatchers("TRACKING_STATUS_" + current.name(), trip.getId());
                }
            }
        }
    }

    private TrackingStatus computeFreshness(Trip trip, Instant now, boolean onStartup) {
        Instant ref = trip.getLastUpdatedAt() != null ? trip.getLastUpdatedAt() : trip.getStartedAt();
        long ageMs = Duration.between(ref, now).toMillis();
        if (ageMs >= appProperties.getTracking().getUnavailableThresholdMs()) {
            return TrackingStatus.UNAVAILABLE;
        }
        if (ageMs >= appProperties.getTracking().getDelayedThresholdMs() || onStartup) {
            return TrackingStatus.DELAYED;
        }
        return TrackingStatus.LIVE;
    }
}
