-- Permisos que el rol da pero a este usuario se le quitan (el administrador los desmarca en su ficha).
CREATE TABLE user_permission_denied (
    user_id       BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    permission_id BIGINT NOT NULL REFERENCES permission(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, permission_id)
);
