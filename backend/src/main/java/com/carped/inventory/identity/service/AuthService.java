package com.carped.inventory.identity.service;

import com.carped.inventory.identity.dto.*;

public interface AuthService {
    TokenResponse login(LoginRequest request, String clientIp);
    TokenResponse refresh(String refreshToken);
    void logout(String refreshToken);
    MeResponse me(String email);
    TokenResponse changePassword(String email, ChangePasswordRequest request);
}
