package com.carped.inventory.identity.service;

import com.carped.inventory.identity.dto.*;

public interface AuthService {
    TokenResponse login(LoginRequest request);
    MeResponse me(String email);
}
