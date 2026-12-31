package com.transport.repository;

import com.transport.entity.Bus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BusRepository extends JpaRepository<Bus, UUID> {

    List<Bus> findByDriverIdAndDeletedFalseOrderByCreatedAtDesc(UUID driverId);

    Optional<Bus> findByIdAndDriverIdAndDeletedFalse(UUID id, UUID driverId);

    boolean existsByRegistrationNumberAndDeletedFalse(String registrationNumber);

    boolean existsByDriverIdAndDeletedFalse(UUID driverId);
}
