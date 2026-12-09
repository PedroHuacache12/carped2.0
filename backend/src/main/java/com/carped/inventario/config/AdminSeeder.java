package com.carped.inventario.config;

import com.carped.inventario.model.Usuario;
import com.carped.inventario.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Crea el primer administrador si no hay ninguno. En producción definir ADMIN_EMAIL y ADMIN_PASSWORD. */
@Component @RequiredArgsConstructor
public class AdminSeeder implements ApplicationRunner {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    @Value("${app.admin.email}") private String email;
    @Value("${app.admin.password}") private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.count() > 0) return;
        Usuario u = new Usuario();
        u.setEmail(email.toLowerCase()); u.setPasswordHash(encoder.encode(password)); u.setRol("ADMIN");
        usuarios.save(u);
    }
}
