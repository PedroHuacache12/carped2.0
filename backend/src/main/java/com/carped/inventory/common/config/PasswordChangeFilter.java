package com.carped.inventory.common.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Con contraseña temporal solo se puede ver el perfil, cambiar la contraseña o salir: el resto de la API responde 403. */
public class PasswordChangeFilter extends OncePerRequestFilter {
    private static final Set<String> ALLOWED = Set.of("/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/auth/logout");

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt && Boolean.TRUE.equals(jwt.getToken().getClaim("mcp")) && !ALLOWED.contains(req.getRequestURI())) {
            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
            res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            res.setCharacterEncoding(StandardCharsets.UTF_8.name());
            res.getWriter().write("{\"status\":403,\"code\":\"PASSWORD_CHANGE_REQUIRED\",\"detail\":\"Debe cambiar su contraseña temporal antes de continuar\"}");
            return;
        }
        chain.doFilter(req, res);
    }
}
