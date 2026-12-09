-- Usuario de acceso (además del correo): único, sin distinguir mayúsculas. Se genera como inicial + apellido (jperez, jperez2…).
ALTER TABLE app_user ADD COLUMN username VARCHAR(40);

UPDATE app_user u SET username = x.base || CASE WHEN x.n = 1 THEN '' ELSE x.n::text END
FROM (SELECT id, base, row_number() OVER (PARTITION BY base ORDER BY id) AS n
      FROM (SELECT id, CASE WHEN email = 'admin@carped.pe' THEN 'admin'
                            ELSE left(regexp_replace(lower(split_part(email, '@', 1)), '[^a-z0-9._-]', '', 'g'), 30) END AS base
            FROM app_user) b) x
WHERE x.id = u.id;

ALTER TABLE app_user ALTER COLUMN username SET NOT NULL;
CREATE UNIQUE INDEX ux_app_user_username ON app_user (lower(username));
