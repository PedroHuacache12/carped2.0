-- Roles personalizados (los 3 de fábrica quedan protegidos) y permisos extra por usuario.
ALTER TABLE role ADD COLUMN system BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE role SET system = TRUE WHERE code IN ('ADMIN', 'ALMACENERO', 'AUDITOR');

CREATE TABLE user_permission (
    user_id       BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permission(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, permission_id)
);
