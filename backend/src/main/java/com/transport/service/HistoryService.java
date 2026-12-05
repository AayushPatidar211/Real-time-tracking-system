package com.transport.service;

import com.transport.dto.response.PageResponse;
import com.transport.dto.response.PassengerTrackingResponse;
import com.transport.entity.PassengerTrackingHistory;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.TrackingHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HistoryService {

    private final TrackingHistoryRepository trackingHistoryRepository;
    private final TrackingService trackingService;

    @Transactional(readOnly = true)
    public PageResponse<PassengerTrackingResponse> getPassengerHistory(UUID passengerId, Pageable pageable) {
        Page<PassengerTrackingResponse> page = trackingHistoryRepository
                .findByPassengerIdWithDetails(passengerId, pageable)
                .map(record -> trackingService.buildTrackingResponse(record, null, false));
        return PageResponse.from(page);
    }

    @Transactional
    public void deletePassengerHistory(UUID passengerId, UUID historyId) {
        PassengerTrackingHistory record = trackingHistoryRepository.findByIdAndPassengerId(historyId, passengerId)
                .orElseThrow(() -> new ResourceNotFoundException("Tracking history record not found", "HISTORY_NOT_FOUND"));
        trackingHistoryRepository.delete(record);
    }
}
