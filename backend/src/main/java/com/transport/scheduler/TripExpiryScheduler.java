package com.transport.scheduler;

import com.transport.config.AppProperties;
import com.transport.dto.response.TripStatusEvent;
import com.transport.entity.PassengerTrackingHistory;
import com.transport.entity.PickupRequest;
import com.transport.entity.Trip;
import com.transport.enums.PassengerTrackingStatus;
import com.transport.enums.PickupRequestStatus;
import com.transport.enums.TripStatus;
import com.transport.repository.PickupRequestRepository;
import com.transport.repository.TrackingHistoryRepository;
import com.transport.repository.TripRepository;
import com.transport.service.PickupService;
import com.transport.websocket.TripEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TripExpiryScheduler {

    private final TripRepository tripRepository;
    private final TrackingHistoryRepository trackingHistoryRepository;
    private final PickupRequestRepository pickupRequestRepository;
    private final PickupService pickupService;
    private final AppProperties appProperties;
    private final TripEventPublisher eventPublisher;

    @Scheduled(initialDelayString = "30000", fixedDelayString = "30000")
    @Transactional
    public void processExpirations() {
        Instant now = Instant.now();
        expirePendingPickupRequests(now);
        expireStaleTrips(now);
    }

    private void expirePendingPickupRequests(Instant now) {
        List<PickupRequest> expired = pickupRequestRepository.findExpiredPending(now);
        for (PickupRequest pr : expired) {
            pr.setStatus(PickupRequestStatus.EXPIRED);
            pickupRequestRepository.save(pr);
            var dto = pickupService.toResponse(pr);
            eventPublisher.sendPickupRequestEvent(pr.getPassenger().getId(), dto);
            eventPublisher.sendPickupRequestEvent(pr.getDriver().getId(), dto);
        }
    }

    private void expireStaleTrips(Instant now) {
        long staleMs = appProperties.getTracking().getStaleTripExpiryMs();
        List<Trip> activeTrips = tripRepository.findAllByStatusWithDetails(TripStatus.ACTIVE);
        for (Trip trip : activeTrips) {
            Instant ref = trip.getLastUpdatedAt() != null ? trip.getLastUpdatedAt() : trip.getStartedAt();
            long ageMs = Duration.between(ref, now).toMillis();
            if (ageMs >= staleMs) {
                log.info("Expiring stale trip {} (last update {} ms ago)", trip.getId(), ageMs);
                trip.setStatus(TripStatus.EXPIRED);
                trip.setEndedAt(now);
                trip.setInterruptionReason("Trip automatically expired due to prolonged GPS inactivity");
                tripRepository.save(trip);

                List<PassengerTrackingHistory> activeTracking =
                        trackingHistoryRepository.findByTripIdAndStatus(trip.getId(), PassengerTrackingStatus.TRACKING);
                for (PassengerTrackingHistory tracking : activeTracking) {
                    tracking.setStatus(PassengerTrackingStatus.BUS_TRIP_ENDED);
                    tracking.setTrackingEndedAt(now);
                }
                trackingHistoryRepository.saveAll(activeTracking);
                pickupRequestRepository.expirePendingByTripId(trip.getId());

                eventPublisher.publishStatus(trip.getId(), TripStatusEvent.builder()
                        .tripId(trip.getId())
                        .status(TripStatus.EXPIRED)
                        .trackingStatus(trip.getTrackingStatus())
                        .endedAt(now)
                        .message("Trip expired due to prolonged inactivity")
                        .timestamp(now)
                        .build());
                eventPublisher.notifySearchWatchers("TRIP_EXPIRED", trip.getId());
            }
        }
    }
}
