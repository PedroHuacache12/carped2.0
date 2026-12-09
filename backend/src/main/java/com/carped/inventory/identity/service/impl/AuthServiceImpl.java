package com.carped.inventory.identity.service.impl;

import com.carped.inventory.common.exception.InvalidCredentialsException;
import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.model.AppUser;
import com.carped.inventory.identity.model.Role;
import com.carped.inventory.identity.repository.AppUserRepository;
import com.carped.inventory.identity.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service @RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    @Value("${app.jwt.minutes}") private long minutes;

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest req) {
        AppUser u = users.findByEmailAndActiveTrue(req.email().trim().toLowerCase())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(u.getEmail()).issuedAt(now).expiresAt(now.plus(minutes, ChronoUnit.MINUTES))
                .claim("uid", u.getId())
                .claim("perms", u.permissionCodes().stream().sorted().toList())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new TokenResponse(jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }

    @Transactional(readOnly = true)
    public MeResponse me(String email) {
        AppUser u = users.findByEmailAndActiveTrue(email).orElseThrow(InvalidCredentialsException::new);
        return new MeResponse(u.getEmail(),
                u.getRoles().stream().map(Role::getCode).sorted().toList(),
                u.permissionCodes().stream().sorted().toList());
    }
}
