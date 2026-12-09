package com.carped.inventory.identity.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.InvalidCredentialsException;
import com.carped.inventory.identity.service.LoginThrottle;
import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.model.AppUser;
import com.carped.inventory.identity.model.RefreshToken;
import com.carped.inventory.identity.model.Role;
import com.carped.inventory.identity.repository.AppUserRepository;
import com.carped.inventory.identity.repository.RefreshTokenRepository;
import com.carped.inventory.identity.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

@Service @RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final AuditService audit;
    private final LoginThrottle throttle;
    @Value("${app.jwt.minutes}") private long accessMinutes;
    @Value("${app.jwt.refresh-days}") private long refreshDays;

    @Transactional
    public TokenResponse login(LoginRequest req, String ip) {
        String email = req.login().trim().toLowerCase();
        throttle.check(email, ip);
        AppUser u = users.findActiveByLogin(email)
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElse(null);
        if (u == null) { throttle.failed(email, ip); throw new InvalidCredentialsException(); }
        throttle.succeeded(email, ip);
        TokenResponse tokens = issue(u);
        audit.other("user", u.getId(), "LOGIN", Map.of("email", u.getEmail()));
        return tokens;
    }

    /**
     * Rotación: cada refresh token sirve una sola vez. Si se presenta uno ya usado (posible robo),
     * se cierran todas las sesiones del usuario. noRollbackFor: la revocación debe persistir.
     */
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public TokenResponse refresh(String raw) {
        RefreshToken t = refreshTokens.findByTokenHash(hash(raw)).orElseThrow(InvalidCredentialsException::new);
        if (t.getRevokedAt() != null) {
            refreshTokens.revokeAllOf(t.getUserId());
            throw new InvalidCredentialsException();
        }
        if (t.getExpiresAt().isBefore(Instant.now())) throw new InvalidCredentialsException();
        AppUser u = users.findById(t.getUserId()).filter(AppUser::isActive).orElseThrow(InvalidCredentialsException::new);
        t.setRevokedAt(Instant.now());
        return issue(u);
    }

    @Transactional
    public void logout(String raw) {
        refreshTokens.findByTokenHash(hash(raw)).ifPresent(t -> { if (t.getRevokedAt() == null) t.setRevokedAt(Instant.now()); });
    }

    @Transactional(readOnly = true)
    public MeResponse me(String email) {
        AppUser u = users.findByEmailAndActiveTrue(email).orElseThrow(InvalidCredentialsException::new);
        return new MeResponse(u.getEmail(), u.getUsername(), u.fullName(), u.getDocumentType(), u.getDocumentNumber(), u.getPhone(), u.getAddress(),
                u.getRoles().stream().map(Role::getCode).sorted().toList(),
                u.permissionCodes().stream().sorted().toList(), u.isMustChangePassword());
    }

    /** Cada persona edita solo su celular y su dirección; el resto de sus datos lo gestiona el administrador. */
    @Transactional
    public MeResponse updateContact(String email, ContactRequest req) {
        AppUser u = users.findByEmailAndActiveTrue(email).orElseThrow(InvalidCredentialsException::new);
        String phone = req.phone() == null || req.phone().isBlank() ? null : req.phone(), address = req.address() == null || req.address().isBlank() ? null : req.address().trim();
        audit.updated("user", u.getId(), Map.of("phone", String.valueOf(u.getPhone()), "address", String.valueOf(u.getAddress())), Map.of("phone", String.valueOf(phone), "address", String.valueOf(address)));
        u.setPhone(phone); u.setAddress(address);
        return me(email);
    }

    /** Cambia la contraseña, cierra todas las demás sesiones y entrega una sesión nueva sin la restricción de cambio. */
    @Transactional
    public TokenResponse changePassword(String email, ChangePasswordRequest req) {
        AppUser u = users.findByEmailAndActiveTrue(email).orElseThrow(InvalidCredentialsException::new);
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) throw new BusinessException("WRONG_PASSWORD", "La contraseña actual no es correcta");
        if (req.newPassword().equalsIgnoreCase(u.getEmail()) || encoder.matches(req.newPassword(), u.getPasswordHash()))
            throw new BusinessException("WEAK_PASSWORD", "La nueva contraseña debe ser distinta de la actual y de su correo");
        u.setPasswordHash(encoder.encode(req.newPassword()));
        u.setMustChangePassword(false);
        users.flush();
        refreshTokens.revokeAllOf(u.getId());
        audit.other("user", u.getId(), "OTHER", Map.of("passwordChanged", true));
        return issue(u);
    }

    private TokenResponse issue(AppUser u) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(u.getEmail()).issuedAt(now).expiresAt(now.plus(accessMinutes, ChronoUnit.MINUTES))
                .claim("uid", u.getId())
                .claim("mcp", u.isMustChangePassword())
                .claim("perms", u.permissionCodes().stream().sorted().toList())
                .build();
        String access = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken rt = new RefreshToken();
        rt.setUserId(u.getId());
        rt.setTokenHash(hash(refresh));
        rt.setExpiresAt(now.plus(refreshDays, ChronoUnit.DAYS));
        refreshTokens.save(rt);
        return new TokenResponse(access, refresh, accessMinutes * 60);
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
