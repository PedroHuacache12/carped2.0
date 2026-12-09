-- Personal (técnicos): nombre separado, sexo, correo y dirección. full_name se conserva (lo componen los nuevos campos) porque lo usan los comprobantes y reportes.
ALTER TABLE employee
    ADD COLUMN first_name       VARCHAR(80),
    ADD COLUMN paternal_surname VARCHAR(60),
    ADD COLUMN maternal_surname VARCHAR(60),
    ADD COLUMN sex              VARCHAR(1) CHECK (sex IN ('M','F')),
    ADD COLUMN email            VARCHAR(150),
    ADD COLUMN address          VARCHAR(200);
