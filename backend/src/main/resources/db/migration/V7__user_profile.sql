-- Datos personales del usuario del sistema (el correo ya existía). Todo opcional en BD: el administrador semilla no los tiene.
ALTER TABLE app_user
    ADD COLUMN first_name        VARCHAR(80),
    ADD COLUMN paternal_surname  VARCHAR(60),
    ADD COLUMN maternal_surname  VARCHAR(60),
    ADD COLUMN sex               VARCHAR(1) CHECK (sex IN ('M','F')),
    ADD COLUMN document_number   VARCHAR(8) CHECK (document_number ~ '^[0-9]{8}$'),
    ADD COLUMN phone             VARCHAR(9)  CHECK (phone ~ '^[0-9]{9}$'),
    ADD COLUMN address           VARCHAR(200);
-- un mismo DNI no puede tener dos usuarios
CREATE UNIQUE INDEX uq_app_user_document ON app_user(document_number) WHERE document_number IS NOT NULL;
