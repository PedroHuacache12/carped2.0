-- Fase 7: el administrador semilla y las contraseñas asignadas por un administrador son temporales.
ALTER TABLE app_user ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
