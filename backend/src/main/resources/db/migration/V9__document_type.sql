-- Tipo de documento: no todos tienen DNI (carné de extranjería, pasaporte, PTP…). Lo existente se considera DNI.
ALTER TABLE app_user DROP CONSTRAINT IF EXISTS app_user_document_number_check;
ALTER TABLE app_user ALTER COLUMN document_number TYPE VARCHAR(20);
ALTER TABLE app_user ADD COLUMN document_type VARCHAR(10) CHECK (document_type IN ('DNI','CE','PASAPORTE','PTP','OTRO'));
UPDATE app_user SET document_type = 'DNI' WHERE document_number IS NOT NULL;
DROP INDEX IF EXISTS uq_app_user_document;
CREATE UNIQUE INDEX uq_app_user_document ON app_user(document_type, document_number) WHERE document_number IS NOT NULL;

ALTER TABLE employee ADD COLUMN document_type VARCHAR(10) CHECK (document_type IN ('DNI','CE','PASAPORTE','PTP','OTRO'));
UPDATE employee SET document_type = 'DNI' WHERE document_number IS NOT NULL;
ALTER TABLE employee DROP CONSTRAINT IF EXISTS employee_document_number_key;
CREATE UNIQUE INDEX uq_employee_document ON employee(document_type, document_number) WHERE document_number IS NOT NULL;
