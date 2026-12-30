package com.transport.repository;

import com.transport.entity.User;
import com.transport.enums.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByMobileNumberAndRole(String mobileNumber, UserRole role);

    boolean existsByMobileNumberAndRole(String mobileNumber, UserRole role);

    Optional<User> findByGoogleSubAndRole(String googleSub, UserRole role);

    Optional<User> findByEmailIgnoreCaseAndRole(String email, UserRole role);
}
