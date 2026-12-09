package com.carped.inventory.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Usuario autenticado de la petición actual (datos del JWT). */
@Component
public class CurrentUser {
    private Authentication auth() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof Jwt)) throw new IllegalStateException("No hay usuario autenticado");
        return a;
    }
    public Long id() { return ((Number) ((Jwt) auth().getPrincipal()).getClaim("uid")).longValue(); }
    public String email() { return auth().getName(); }
    public boolean has(String permission) {
        for (GrantedAuthority g : auth().getAuthorities()) if (g.getAuthority().equals(permission)) return true;
        return false;
    }
}
