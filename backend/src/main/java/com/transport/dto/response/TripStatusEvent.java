package com.transport.dto.response;

import com.transport.enums.TrackingStatus;
import com.transport.enums.TripStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TripStatusEvent {
    private UUID tripId;
    private TripStatus status;
    private TrackingStatus trackingStatus;
    private String interruptionReason;
    private Instant endedAt;
    private String message;
    private Instant timestamp;
}
