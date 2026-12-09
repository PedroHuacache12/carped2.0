package com.carped.inventario.service;

import com.carped.inventario.dto.*;

public interface AuthService {
    TokenResponse login(LoginRequest req);
}
