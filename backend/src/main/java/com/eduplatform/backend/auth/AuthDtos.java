package com.eduplatform.backend.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AuthDtos {
    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 60) String username,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotBlank @Size(max = 150) String fullName,
            @NotNull UserRole role,
            Long defaultGradeId
    ) {}

    public record LoginRequest(
            @NotBlank String usernameOrEmail,
            @NotBlank String password
    ) {}

    public record RefreshRequest(
            @NotBlank String refreshToken
    ) {}

    public record UpdateProfileRequest(
            @Size(max = 150) String fullName,
            String avatarUrl,
            Long defaultGradeId
    ) {}

    public record UpdateUserStatusRequest(
            @NotNull UserStatus status
    ) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 6, max = 100) String newPassword
    ) {}

    public record AdminCreateUserRequest(
            @NotBlank @Size(min = 3, max = 60) String username,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotBlank @Size(max = 150) String fullName,
            @NotNull UserRole role,
            Long defaultGradeId
    ) {}

    public record UserSummary(
            Long id,
            String username,
            String email,
            String fullName,
            String avatarUrl,
            UserRole role,
            UserStatus status,
            Long defaultGradeId,
            Instant createdAt
    ) {
        public static UserSummary from(User u) {
            return new UserSummary(
                    u.getId(), u.getUsername(), u.getEmail(), u.getFullName(),
                    u.getAvatarUrl(), u.getRole(), u.getStatus(), u.getDefaultGradeId(), u.getCreatedAt()
            );
        }
    }

    public record AuthTokenResponse(
            String accessToken,
            String refreshToken,
            UserSummary user
    ) {}
}
