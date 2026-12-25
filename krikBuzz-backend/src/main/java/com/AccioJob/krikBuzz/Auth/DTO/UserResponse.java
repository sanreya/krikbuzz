package com.AccioJob.krikBuzz.Auth.DTO;

import com.AccioJob.krikBuzz.Enum.UserRole;

public record UserResponse(
        Long id,
        String email,
        String name,
        UserRole role
) {}
