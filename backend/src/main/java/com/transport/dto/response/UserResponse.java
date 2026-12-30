package com.transport.dto.response;

import com.transport.enums.AuthProvider;
import com.transport.enums.UserRole;
import com.transport.enums.VerificationStatus;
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
public class UserResponse {
    private UUID id;
    private String fullName;
    private String mobileNumber;
    private String email;
    private boolean emailVerified;
    private AuthProvider authProvider;
    private String avatarUrl;
    private boolean hasPassword;
    private UserRole role;
    private boolean mobileVerified;
    private VerificationStatus verificationStatus;
    private Instant createdAt;
}
