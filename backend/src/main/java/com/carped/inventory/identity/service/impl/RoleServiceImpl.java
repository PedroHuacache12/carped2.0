package com.carped.inventory.identity.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.model.*;
import com.carped.inventory.identity.repository.*;
import com.carped.inventory.identity.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class RoleServiceImpl implements RoleService {
    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final RefreshTokenRepository refreshTokens;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<PermissionResponse> permissions() {
        return permissions.findAll().stream().sorted(Comparator.comparing(Permission::getCode)).map(p -> new PermissionResponse(p.getCode(), p.getDescription())).toList();
    }

    public RoleResponse create(RoleRequest req) {
        Role r = new Role();
        r.setName(req.name().trim());
        r.setCode(freeCode(r.getName()));
        r.setPermissions(resolve(req.permissions()));
        roles.save(r);
        audit.created("role", r.getId(), Map.of("code", r.getCode(), "name", r.getName(), "permissions", codes(r)));
        return dto(r);
    }

    public RoleResponse update(Long id, RoleRequest req) {
        Role r = editable(id);
        Map<String, Object> before = Map.of("name", r.getName(), "permissions", codes(r));
        r.setName(req.name().trim());
        r.setPermissions(resolve(req.permissions()));
        roles.flush();
        audit.updated("role", r.getId(), before, Map.of("name", r.getName(), "permissions", codes(r)));
        roles.userIds(id).forEach(refreshTokens::revokeAllOf);   // los permisos viajan en el token: se vuelve a iniciar sesión al vencer el actual
        return dto(r);
    }

    public void delete(Long id) {
        Role r = editable(id);
        if (roles.countUsers(id) > 0) throw new BusinessException("ROLE_IN_USE", "El rol está asignado a usuarios; quítelo de ellos primero");
        roles.delete(r);
        audit.other("role", id, "OTHER", Map.of("roleRemoved", r.getCode()));
    }

    private Role editable(Long id) {
        Role r = roles.findById(id).orElseThrow(() -> new NotFoundException("Rol no encontrado: " + id));
        if (r.isSystem()) throw new BusinessException("SYSTEM_ROLE", "Los roles de fábrica no se modifican; duplíquelo para crear uno propio");
        return r;
    }

    private Set<Permission> resolve(Set<String> codes) {
        Set<Permission> out = new HashSet<>();
        for (String c : codes) out.add(permissions.findByCode(c).orElseThrow(() -> new BusinessException("UNKNOWN_PERMISSION", "Permiso inexistente: " + c)));
        return out;
    }

    private static List<String> codes(Role r) { return r.getPermissions().stream().map(Permission::getCode).sorted().toList(); }

    /** CODIGO_EN_MAYUSCULAS a partir del nombre; si existe, se agrega un número. */
    private String freeCode(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        base = base.isEmpty() ? "ROL" : base.length() > 26 ? base.substring(0, 26) : base;
        String c = base;
        for (int n = 2; roles.existsByCode(c); n++) c = base + "_" + n;
        return c;
    }

    private RoleResponse dto(Role r) {
        return new RoleResponse(r.getId(), r.getCode(), r.getName(), r.isSystem(), roles.countUsers(r.getId()), codes(r));
    }
}
