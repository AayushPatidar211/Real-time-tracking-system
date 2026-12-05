package com.transport.websocket;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.transport.dto.response.*;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class TripEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    // Tracks passengers with recent search queries so we can push search invalidation events to /user/queue/search-updates
    private final Cache<UUID, Instant> activeSearchWatchers = Caffeine.newBuilder()
            .maximumSize(5000)
            .expireAfterWrite(Duration.ofMinutes(15))
            .build();

    public void registerSearchWatcher(UUID passengerId) {
        if (passengerId != null) {
            activeSearchWatchers.put(passengerId, Instant.now());
        }
    }

    public void publishLocation(UUID tripId, TripLocationEvent event) {
        messagingTemplate.convertAndSend("/topic/trip/" + tripId + "/location", event);
    }

    public void publishStatus(UUID tripId, TripStatusEvent event) {
        messagingTemplate.convertAndSend("/topic/trip/" + tripId + "/status", event);
    }

    public void publishTrackingStatus(UUID tripId, TripStatusEvent event) {
        messagingTemplate.convertAndSend("/topic/trip/" + tripId + "/tracking-status", event);
    }

    public void publishRouteUpdate(UUID tripId, TripRouteEvent event) {
        messagingTemplate.convertAndSend("/topic/trip/" + tripId + "/route", event);
    }

    public void notifySearchWatchers(String reason, UUID tripId) {
        SearchInvalidationEvent event = SearchInvalidationEvent.builder()
                .reason(reason)
                .tripId(tripId)
                .timestamp(Instant.now())
                .build();
        for (UUID passengerId : activeSearchWatchers.asMap().keySet()) {
            messagingTemplate.convertAndSendToUser(
                    passengerId.toString(),
                    "/queue/search-updates",
                    event);
        }
    }

    public void sendPickupRequestEvent(UUID targetUserId, Object payload) {
        messagingTemplate.convertAndSendToUser(
                targetUserId.toString(),
                "/queue/pickup-requests",
                payload);
    }

    public void sendErrorToUser(UUID userId, String code, String message) {
        messagingTemplate.convertAndSendToUser(
                userId.toString(),
                "/queue/errors",
                ErrorResponse.builder()
                        .success(false)
                        .code(code)
                        .message(message)
                        .timestamp(Instant.now())
                        .build());
    }
}
