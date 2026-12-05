package com.transport.dto.request;

import com.transport.enums.PickupRequestStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class RespondPickupRequestDto {

    private UUID requestId;

    @NotNull(message = "Decision status is required")
    private PickupRequestStatus status; // ACKNOWLEDGED or DECLINED
}
