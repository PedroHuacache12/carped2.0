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
    private final PermissionRepository permissions;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final CurrentUser current;

    @Transactional(readOnly = true)
    public List<UserResponse> list() { return users.findAll().stream().sorted(Comparator.comparing(AppUser::getEmail)).map(this::dto).toList(); }

    @Transactional(readOnly = true)
    public List<RoleResponse> roles() {
        return roles.findAll().stream().sorted(Comparator.comparing(Role::getCode))
                .map(r -> new RoleResponse(r.getId(), r.getCode(), r.getName(), r.isSystem(), roles.countUsers(r.getId()), r.getPermissions().stream().map(Permission::getCode).sorted().toList())).toList();
    }

    public UserResponse create(UserCreateRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmail(email))
            throw new BusinessException("EMAIL_TAKEN", "Ya existe un usuario con ese correo");
        AppUser u = new AppUser();
        u.setEmail(email);
        u.setUsername(req.username() != null ? chosenUsername(req.username(), -1L) : freeUsername(baseUsername(req.firstName(), req.paternalSurname(), email)));
        u.setPasswordHash(encoder.encode(req.password()));
        u.setMustChangePassword(true);   // la contraseña que asigna el administrador es temporal
        u.setEmployeeId(req.employeeId());
        u.setRoles(resolve(req.roles()));
        u.setExtraPermissions(resolveExtras(req.extraPermissions()));
        u.setDeniedPermissions(resolveExtras(req.deniedPermissions()));
        applyProfile(u, req.firstName(), req.paternalSurname(), req.maternalSurname(), req.sex(), req.documentType(), req.documentNumber(), req.phone(), req.address());
        users.save(u);
        audit.created("user", u.getId(), snapshot(u));
        return dto(u);
    }

    public UserResponse update(Long id, UserUpdateRequest req) {
        AppUser u = users.findById(id).orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + id));
        if (!req.active() && u.getId().equals(current.id()))
            throw new BusinessException("CANNOT_DEACTIVATE_SELF", "No puede desactivar su propio usuario");
        Map<String, Object> before = snapshot(u);
        if (req.username() != null) u.setUsername(chosenUsername(req.username(), u.getId()));
        u.setActive(req.active());
        u.setEmployeeId(req.employeeId());
        u.setRoles(resolve(req.roles()));
        u.setExtraPermissions(resolveExtras(req.extraPermissions()));
        u.setDeniedPermissions(resolveExtras(req.deniedPermissions()));
        applyProfile(u, req.firstName(), req.paternalSurname(), req.maternalSurname(), req.sex(), req.documentType(), req.documentNumber(), req.phone(), req.address());
        Map<String, Object> after = snapshot(u);
        boolean accessChanged = !Objects.equals(before.get("roles"), after.get("roles")) || !Objects.equals(before.get("extraPermissions"), after.get("extraPermissions")) || !Objects.equals(before.get("deniedPermissions"), after.get("deniedPermissions"));
        if (req.password() != null && !req.password().isBlank()) {
            u.setPasswordHash(encoder.encode(req.password()));
            u.setMustChangePassword(true);
            after.put("passwordChanged", true);
        }
        if (!req.active() || accessChanged || after.containsKey("passwordChanged")) refreshTokens.revokeAllOf(u.getId());   // cierra sesiones
        audit.updated("user", u.getId(), before, after);
        return dto(u);
    }

    /** inicial del nombre + apellido paterno, sin tildes ni espacios; si no hay nombre, lo que va antes de la @ del correo. */
    static String baseUsername(String first, String paternal, String email) {
        String raw = first != null && !first.isBlank() && paternal != null && !paternal.isBlank()
                ? first.trim().substring(0, 1) + paternal : email.substring(0, email.indexOf('@'));
        String s = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().replaceAll("[^a-z0-9._-]", "");
        s = s.length() > 26 ? s.substring(0, 26) : s;
        return s.length() < 3 ? "usuario" : s;
    }
    /** Primer nombre libre: jperez, jperez2, jperez3… */
    private String freeUsername(String base) {
        String c = base;
        for (int n = 2; users.usernameTaken(c, -1L); n++) c = base + n;
        return c;
    }
    private String chosenUsername(String username, Long id) {
        if (users.usernameTaken(username, id)) throw new BusinessException("USERNAME_TAKEN", "Ya existe un usuario con ese nombre de usuario");
        return username;
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private void applyProfile(AppUser u, String first, String pat, String mat, String sex, String docType, String dni, String phone, String address) {
        dni = com.carped.inventory.common.validation.DocumentType.normalize(dni);
        String type = dni == null ? null : com.carped.inventory.common.validation.DocumentType.of(docType).name();
        if (dni != null && users.existsByDocumentTypeAndDocumentNumberAndIdNot(type, dni, u.getId() == null ? -1L : u.getId()))
            throw new BusinessException("DOCUMENT_TAKEN", "Ya existe un usuario con ese documento");
        u.setFirstName(blank(first)); u.setPaternalSurname(blank(pat)); u.setMaternalSurname(blank(mat));
        u.setSex(blank(sex)); u.setDocumentType(type); u.setDocumentNumber(dni); u.setPhone(blank(phone)); u.setAddress(blank(address));
    }

    private Set<Permission> resolveExtras(Set<String> codes) {
        Set<Permission> out = new HashSet<>();
        if (codes != null) for (String c : codes) out.add(permissions.findByCode(c).orElseThrow(() -> new BusinessException("UNKNOWN_PERMISSION", "Permiso inexistente: " + c)));
        return out;
    }

    private Set<Role> resolve(Set<String> codes) {
        Set<Role> out = new HashSet<>();
        for (String c : codes) out.add(roles.findByCode(c).orElseThrow(() -> new BusinessException("UNKNOWN_ROLE", "Rol inexistente: " + c)));
        return out;
    }
    private Map<String, Object> snapshot(AppUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("email", u.getEmail()); m.put("username", u.getUsername()); m.put("fullName", u.fullName()); m.put("active", u.isActive()); m.put("employeeId", u.getEmployeeId());
        m.put("roles", u.getRoles().stream().map(Role::getCode).sorted().toList());
        m.put("extraPermissions", u.getExtraPermissions().stream().map(Permission::getCode).sorted().toList());
        m.put("deniedPermissions", u.getDeniedPermissions().stream().map(Permission::getCode).sorted().toList());
        return m;
    }
    private UserResponse dto(AppUser u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getUsername(), u.isActive(), u.getEmployeeId(), u.getRoles().stream().map(Role::getCode).sorted().toList(),
                u.fullName(), u.getFirstName(), u.getPaternalSurname(), u.getMaternalSurname(), u.getSex(), u.getDocumentType(), u.getDocumentNumber(), u.getPhone(), u.getAddress(),
                u.getExtraPermissions().stream().map(Permission::getCode).sorted().toList(),
                u.getDeniedPermissions().stream().map(Permission::getCode).sorted().toList());
    }
}
