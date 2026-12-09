package com.carped.inventory.identity.service;

import com.carped.inventory.identity.model.AppUser;
import com.carped.inventory.identity.repository.AppUserRepository;
import com.carped.inventory.identity.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Crea el primer administrador si no hay usuarios. En perfil prod exige ADMIN_PASSWORD propio. */
@Component @RequiredArgsConstructor @lombok.extern.slf4j.Slf4j
public class AdminSeeder implements ApplicationRunner {
    private static final String DEFAULT_PASSWORD = "cambiar123";
    private final AppUserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final Environment env;
    @Value("${app.admin.email}") private String email;
    @Value("${app.admin.password:}") private String password;
    @Value("${app.admin.must-change-password:true}") private boolean mustChange;

    private static String generatePassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    @Override @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        if (password.isBlank()) {                         // despliegue automático: contraseña aleatoria, visible una sola vez en el registro
            password = generatePassword();
            log.warn("=== PRIMER ARRANQUE === Administrador: {} · contraseña temporal: {} (se le exigirá cambiarla al ingresar)", email, password);
        }
        if (env.acceptsProfiles(Profiles.of("prod")) && DEFAULT_PASSWORD.equals(password))
            throw new IllegalStateException("En producción defina ADMIN_PASSWORD");
        AppUser u = new AppUser();
        u.setEmail(email.toLowerCase());
        u.setUsername("admin");
        u.setPasswordHash(encoder.encode(password));
        u.setMustChangePassword(mustChange);
        u.getRoles().add(roles.findByCode("ADMIN").orElseThrow());
        users.save(u);
    }
}
