package com.transport.service;

import com.transport.dto.request.BusRequest;
import com.transport.dto.response.BusResponse;
import com.transport.entity.Bus;
import com.transport.entity.User;
import com.transport.enums.TripStatus;
import com.transport.enums.VerificationStatus;
import com.transport.exception.ConflictException;
import com.transport.exception.ResourceNotFoundException;
import com.transport.repository.BusRepository;
import com.transport.repository.TripRepository;
import com.transport.repository.UserRepository;
import com.transport.validation.IndianRegistrationValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BusService {

    private final BusRepository busRepository;
    private final UserRepository userRepository;
    private final TripRepository tripRepository;

    @Transactional
    public BusResponse createBus(UUID driverId, BusRequest request) {
        User driver = userRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver account not found", "USER_NOT_FOUND"));
        if (busRepository.existsByDriverIdAndDeletedFalse(driverId)) {
            throw new ConflictException(
                    "You can only register one active bus at a time. Please delete your existing bus before adding a new one.",
                    "DRIVER_BUS_LIMIT_REACHED");
        }
        String normalizedReg = IndianRegistrationValidator.normalizeAndValidate(request.getRegistrationNumber());
        if (busRepository.existsByRegistrationNumberAndDeletedFalse(normalizedReg)) {
            throw new ConflictException(
                    "A bus with registration number " + normalizedReg + " is already registered.",
                    "DUPLICATE_BUS_REGISTRATION");
        }

        Bus bus = Bus.builder()
                .driver(driver)
                .busName(request.getBusName().trim())
                .registrationNumber(normalizedReg)
                .ownershipVerificationStatus(VerificationStatus.OWNERSHIP_UNVERIFIED)
                .build();
        bus = busRepository.save(bus);
        return toResponse(bus, driver.getFullName(), false);
    }

    @Transactional(readOnly = true)
    public List<BusResponse> getMyBuses(UUID driverId) {
        User driver = userRepository.findById(driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found"));
        return busRepository.findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(driverId).stream()
                .map(bus -> toResponse(bus, driver.getFullName(),
                        tripRepository.existsByBusIdAndStatus(bus.getId(), TripStatus.ACTIVE)))
                .toList();
    }

    @Transactional(readOnly = true)
    public BusResponse getBus(UUID driverId, UUID busId) {
        Bus bus = busRepository.findByIdAndDriverIdAndDeletedFalse(busId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found", "BUS_NOT_FOUND"));
        boolean active = tripRepository.existsByBusIdAndStatus(bus.getId(), TripStatus.ACTIVE);
        return toResponse(bus, bus.getDriver().getFullName(), active);
    }

    @Transactional
    public BusResponse updateBus(UUID driverId, UUID busId, BusRequest request) {
        Bus bus = busRepository.findByIdAndDriverIdAndDeletedFalse(busId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found", "BUS_NOT_FOUND"));
        if (tripRepository.existsByBusIdAndStatus(busId, TripStatus.ACTIVE)) {
            throw new ConflictException(
                    "Cannot modify bus details while it is assigned to an active trip.",
                    "BUS_IN_ACTIVE_TRIP");
        }

        String normalizedReg = IndianRegistrationValidator.normalizeAndValidate(request.getRegistrationNumber());
        if (!normalizedReg.equals(bus.getRegistrationNumber())
                && busRepository.existsByRegistrationNumberAndDeletedFalse(normalizedReg)) {
            throw new ConflictException(
                    "A bus with registration number " + normalizedReg + " is already registered.",
                    "DUPLICATE_BUS_REGISTRATION");
        }

        bus.setBusName(request.getBusName().trim());
        bus.setRegistrationNumber(normalizedReg);
        bus = busRepository.save(bus);
        return toResponse(bus, bus.getDriver().getFullName(), false);
    }

    @Transactional
    public void deleteBus(UUID driverId, UUID busId) {
        Bus bus = busRepository.findByIdAndDriverIdAndDeletedFalse(busId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Bus not found", "BUS_NOT_FOUND"));
        if (tripRepository.existsByBusIdAndStatus(busId, TripStatus.ACTIVE)) {
            throw new ConflictException(
                    "Cannot delete this bus while an active trip is in progress. End the trip first.",
                    "BUS_IN_ACTIVE_TRIP");
        }
        bus.setDeleted(true);
        bus.setDeletedAt(Instant.now());
        busRepository.save(bus);
    }

    public static BusResponse toResponse(Bus bus, String driverName, boolean inActiveTrip) {
        return BusResponse.builder()
                .id(bus.getId())
                .driverId(bus.getDriver().getId())
                .driverName(driverName)
                .busName(bus.getBusName())
                .registrationNumber(bus.getRegistrationNumber())
                .ownershipVerificationStatus(bus.getOwnershipVerificationStatus())
                .inActiveTrip(inActiveTrip)
                .createdAt(bus.getCreatedAt())
                .updatedAt(bus.getUpdatedAt())
                .build();
    }
}
