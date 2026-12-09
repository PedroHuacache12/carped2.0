package com.carped.inventory.identity.dto;

public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds) {}
