package com.eduplatform.backend.auth;

import com.eduplatform.backend.common.security.CurrentUser;
import com.eduplatform.backend.common.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthDtos.UserSummary> register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    @PostMapping("/auth/login")
    public ApiResponse<AuthDtos.AuthTokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    @PostMapping("/auth/refresh")
    public ApiResponse<AuthDtos.AuthTokenResponse> refresh(@Valid @RequestBody AuthDtos.RefreshRequest req) {
        return ApiResponse.ok(authService.refresh(req));
    }

    @GetMapping("/me")
    public ApiResponse<AuthDtos.UserSummary> me(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(authService.getProfile(user.id()));
    }

    @PatchMapping("/me")
    public ApiResponse<AuthDtos.UserSummary> updateMe(@AuthenticationPrincipal CurrentUser user,
                                                      @Valid @RequestBody AuthDtos.UpdateProfileRequest req) {
        return ApiResponse.ok(authService.updateProfile(user.id(), req));
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<AuthDtos.UserSummary>> listUsers(@RequestParam(required = false) UserRole role,
                                                             @RequestParam(required = false) UserStatus status) {
        return ApiResponse.ok(authService.listUsersForAdmin(role, status));
    }

    @PatchMapping("/admin/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AuthDtos.UserSummary> updateUserStatus(@PathVariable Long id,
                                                              @Valid @RequestBody AuthDtos.UpdateUserStatusRequest req) {
        return ApiResponse.ok(authService.updateUserStatus(id, req.status()));
    }

    @PostMapping("/auth/change-password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal CurrentUser user,
                                            @Valid @RequestBody AuthDtos.ChangePasswordRequest req) {
        authService.changePassword(user.id(), req);
        return ApiResponse.ok();
    }

    @PostMapping("/auth/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal CurrentUser user) {
        authService.logout(user.id());
        return ApiResponse.ok();
    }

    @PostMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthDtos.UserSummary> adminCreateUser(@Valid @RequestBody AuthDtos.AdminCreateUserRequest req) {
        return ApiResponse.ok(authService.adminCreateUser(req));
    }
}
