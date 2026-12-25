package com.AccioJob.krikBuzz.Auth.DTO;

public record AuthResponse(
        String token,
        UserResponse user
) {}
