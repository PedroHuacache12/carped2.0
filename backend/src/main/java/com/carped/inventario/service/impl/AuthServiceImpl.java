package com.carped.inventario.service.impl;

import com.carped.inventario.dto.*;
import com.carped.inventario.exception.BusinessException;
import com.carped.inventario.model.Usuario;
import com.carped.inventario.repository.UsuarioRepository;
import com.carped.inventario.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service @RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    @Value("${app.jwt.horas}") private long horas;

    public TokenResponse login(LoginRequest req) {
        Usuario u = usuarios.findByEmailAndActivoTrue(req.email().trim().toLowerCase())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new BusinessException("Credenciales inválidas"));
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(u.getEmail()).issuedAt(ahora).expiresAt(ahora.plus(horas, ChronoUnit.HOURS))
                .claim("rol", u.getRol()).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new TokenResponse(jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }
}
