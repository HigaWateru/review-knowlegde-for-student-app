package com.eduplatform.backend.auth;

import com.eduplatform.backend.common.exception.BusinessException;
import com.eduplatform.backend.common.exception.ErrorCode;
import com.eduplatform.backend.common.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthDtos.UserSummary register(AuthDtos.RegisterRequest req) {
        if (req.role() == UserRole.ADMIN) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Không thể tự đăng ký vai trò Admin.");
        }
        String username = req.username().trim().toLowerCase();
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Tên đăng nhập đã tồn tại.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Email đã được sử dụng.");
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName().trim());
        user.setRole(req.role());
        // Students activate immediately; Teachers require Admin approval (FR-AUTH-01)
        user.setStatus(req.role() == UserRole.TEACHER ? UserStatus.PENDING_APPROVAL : UserStatus.ACTIVE);
        user.setDefaultGradeId(req.defaultGradeId());
        return AuthDtos.UserSummary.from(userRepository.save(user));
    }

    @Transactional
    public AuthDtos.AuthTokenResponse login(AuthDtos.LoginRequest req) {
        String key = req.usernameOrEmail().trim().toLowerCase();
        User user = userRepository.findByUsername(key)
                .or(() -> userRepository.findByEmail(key))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        ensureActive(user);
        return issueTokens(user);
    }

    @Transactional
    public AuthDtos.AuthTokenResponse refresh(AuthDtos.RefreshRequest req) {
        String hash = jwtService.hashToken(req.refreshToken());
        RefreshToken rt = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (rt.getRevokedAt() != null || rt.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        User user = userRepository.findById(rt.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        ensureActive(user);
        rt.setRevokedAt(Instant.now());
        refreshTokenRepository.save(rt);
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserSummary getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        return AuthDtos.UserSummary.from(user);
    }

    @Transactional
    public AuthDtos.UserSummary updateProfile(Long userId, AuthDtos.UpdateProfileRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (req.fullName() != null && !req.fullName().isBlank()) {
            user.setFullName(req.fullName().trim());
        }
        if (req.avatarUrl() != null) {
            user.setAvatarUrl(req.avatarUrl());
        }
        if (req.defaultGradeId() != null) {
            user.setDefaultGradeId(req.defaultGradeId());
        }
        return AuthDtos.UserSummary.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<AuthDtos.UserSummary> listUsersForAdmin(UserRole role, UserStatus status) {
        List<User> users;
        if (role != null && status != null) {
            users = userRepository.findByRoleAndStatus(role, status);
        } else if (role != null) {
            users = userRepository.findByRole(role);
        } else if (status != null) {
            users = userRepository.findByStatus(status);
        } else {
            users = userRepository.findAll();
        }
        return users.stream().map(AuthDtos.UserSummary::from).toList();
    }

    @Transactional
    public AuthDtos.UserSummary updateUserStatus(Long targetUserId, UserStatus newStatus) {
        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        user.setStatus(newStatus);
        userRepository.save(user);
        // Immediately revoke active refresh tokens when locked or rejected (FR-AUTH-03)
        if (newStatus == UserStatus.LOCKED || newStatus == UserStatus.REJECTED) {
            refreshTokenRepository.revokeAllForUser(targetUserId, Instant.now());
        }
        return AuthDtos.UserSummary.from(user);
    }

    @Transactional
    public void changePassword(Long userId, AuthDtos.ChangePasswordRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Mật khẩu hiện tại không đúng.");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional
    public void logout(Long userId) {
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
    }

    @Transactional
    public AuthDtos.UserSummary adminCreateUser(AuthDtos.AdminCreateUserRequest req) {
        String username = req.username().trim().toLowerCase();
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Tên đăng nhập đã tồn tại.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Email đã được sử dụng.");
        }
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName().trim());
        user.setRole(req.role());
        user.setStatus(UserStatus.ACTIVE);
        user.setDefaultGradeId(req.defaultGradeId());
        return AuthDtos.UserSummary.from(userRepository.save(user));
    }

    private void ensureActive(User user) {
        if (user.getStatus() == UserStatus.LOCKED) {
            throw new BusinessException(ErrorCode.ACCOUNT_LOCKED);
        }
        if (user.getStatus() == UserStatus.PENDING_APPROVAL) {
            throw new BusinessException(ErrorCode.ACCOUNT_PENDING_APPROVAL);
        }
        if (user.getStatus() == UserStatus.REJECTED) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản đã bị từ chối phê duyệt.");
        }
    }

    private AuthDtos.AuthTokenResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefresh = jwtService.generateRawRefreshToken();
        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId());
        rt.setTokenHash(jwtService.hashToken(rawRefresh));
        rt.setExpiresAt(jwtService.calculateRefreshExpiry());
        refreshTokenRepository.save(rt);
        return new AuthDtos.AuthTokenResponse(accessToken, rawRefresh, AuthDtos.UserSummary.from(user));
    }
}
