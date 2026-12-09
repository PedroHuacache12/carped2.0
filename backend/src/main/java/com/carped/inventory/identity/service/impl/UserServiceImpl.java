package com.carped.inventory.identity.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.model.*;
import com.carped.inventory.identity.repository.*;
import com.carped.inventory.identity.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class UserServiceImpl implements UserService {
    private final AppUserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final CurrentUser current;

    @Transactional(readOnly = true)
    public List<UserResponse> list() { return users.findAll().stream().sorted(Comparator.comparing(AppUser::getEmail)).map(this::dto).toList(); }

    @Transactional(readOnly = true)
    public List<RoleResponse> roles() {
        return roles.findAll().stream().sorted(Comparator.comparing(Role::getCode))
                .map(r -> new RoleResponse(r.getCode(), r.getName(), r.getPermissions().stream().map(Permission::getCode).sorted().toList())).toList();
    }

    public UserResponse create(UserCreateRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmail(email))
            throw new BusinessException("EMAIL_TAKEN", "Ya existe un usuario con ese correo");
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setMustChangePassword(true);   // la contraseña que asigna el administrador es temporal
        u.setEmployeeId(req.employeeId());
        u.setRoles(resolve(req.roles()));
        users.save(u);
        audit.created("user", u.getId(), snapshot(u));
        return dto(u);
    }

    public UserResponse update(Long id, UserUpdateRequest req) {
        AppUser u = users.findById(id).orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));
        if (!req.active() && u.getId().equals(current.id()))
            throw new BusinessException("CANNOT_DEACTIVATE_SELF", "No puede desactivar su propio usuario");
        Map<String, Object> before = snapshot(u);
        u.setActive(req.active());
        u.setEmployeeId(req.employeeId());
        u.setRoles(resolve(req.roles()));
        Map<String, Object> after = snapshot(u);
        if (req.password() != null && !req.password().isBlank()) {
            u.setPasswordHash(encoder.encode(req.password()));
            u.setMustChangePassword(true);
            after.put("passwordChanged", true);
        }
        if (!req.active() || after.containsKey("passwordChanged")) refreshTokens.revokeAllOf(u.getId());   // cierra sesiones
        audit.updated("user", u.getId(), before, after);
        return dto(u);
    }

    private Set<Role> resolve(Set<String> codes) {
        Set<Role> out = new HashSet<>();
        for (String c : codes) out.add(roles.findByCode(c).orElseThrow(() -> new BusinessException("UNKNOWN_ROLE", "Rol inexistente: " + c)));
        return out;
    }
    private Map<String, Object> snapshot(AppUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("email", u.getEmail()); m.put("active", u.isActive()); m.put("employeeId", u.getEmployeeId());
        m.put("roles", u.getRoles().stream().map(Role::getCode).sorted().toList());
        return m;
    }
    private UserResponse dto(AppUser u) {
        return new UserResponse(u.getId(), u.getEmail(), u.isActive(), u.getEmployeeId(), u.getRoles().stream().map(Role::getCode).sorted().toList());
    }
}
