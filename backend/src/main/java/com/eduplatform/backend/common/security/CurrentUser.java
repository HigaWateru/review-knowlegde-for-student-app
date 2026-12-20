package com.eduplatform.backend.common.security;

import com.eduplatform.backend.auth.UserRole;

public record CurrentUser(
        Long id,
        String username,
        UserRole role
) {
    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }

    public boolean isTeacher() {
        return role == UserRole.TEACHER;
    }

    public boolean isStudent() {
        return role == UserRole.STUDENT;
    }
}
