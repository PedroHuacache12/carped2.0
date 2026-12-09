-- Almacenamiento de archivos en la propia base (despliegues sin disco persistente, ej. Railway) y secretos generados al primer arranque.
CREATE TABLE stored_file (
    storage_key VARCHAR(300) PRIMARY KEY,
    content     BYTEA        NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE app_secret (
    name  VARCHAR(40)  PRIMARY KEY,
    value VARCHAR(200) NOT NULL
);
