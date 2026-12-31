INSERT INTO permission (code, description) VALUES
 ('asset:read',      'Consultar herramientas y su historial'),
 ('asset:write',     'Registrar, editar, mover y cambiar el estado de herramientas'),
 ('location:read',   'Consultar ubicaciones'),
 ('location:manage', 'Administrar ubicaciones'),
 ('report:read',     'Ver y exportar reportes'),
 ('user:manage',     'Administrar usuarios'),
 ('role:manage',     'Administrar roles'),
 ('settings:manage', 'Configuración (tipos de ubicación)');

INSERT INTO role (code, name, system) VALUES
 ('ADMIN', 'Administrador', TRUE), ('ALMACENERO', 'Almacenero', TRUE), ('AUDITOR', 'Solo lectura', TRUE);

INSERT INTO role_permission SELECT r.id, p.id FROM role r CROSS JOIN permission p WHERE r.code = 'ADMIN';
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('asset:read','asset:write','location:read','location:manage','report:read') WHERE r.code = 'ALMACENERO';
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('asset:read','location:read','report:read') WHERE r.code = 'AUDITOR';

-- Lo justo para empezar (de lo grande a lo chico); cada empresa agrega los suyos en Ubicaciones › Tipos.
-- PISO: el plano 3D dibuja cada piso a su altura (Sótano, Piso 1, Piso 2…).
INSERT INTO location_type (code, name) VALUES
 ('ALMACEN','Almacén'), ('PISO','Piso'), ('ALTILLO','Altillo'), ('ZONA','Zona'), ('PATIO','Patio'),
 ('ESTANTE','Estante'), ('NIVEL','Nivel'), ('CAJA','Caja');

INSERT INTO label_template (name, page_width_mm, page_height_mm, columns, rows, label_width_mm, label_height_mm,
                            margin_top_mm, margin_left_mm, gap_x_mm, gap_y_mm) VALUES
 ('Rollo 50 x 25 mm', 50, 25, 1, 1, 50, 25, 0, 0, 0, 0),
 ('Rollo 70 x 35 mm', 70, 35, 1, 1, 70, 35, 0, 0, 0, 0),
 ('Rollo 40 x 15 mm (herramientas pequeñas)', 40, 15, 1, 1, 40, 15, 0, 0, 0, 0),
 ('Rollo 30 x 12 mm (herramientas muy pequeñas)', 30, 12, 1, 1, 30, 12, 0, 0, 0, 0),
 ('Hoja A4 · 3 x 7 (63.5 x 38.1 mm)', 210, 297, 3, 7, 63.5, 38.1, 15.15, 7.2, 2.5, 0),
 ('Hoja A4 · 2 x 4 (99.1 x 67.7 mm)', 210, 297, 2, 4, 99.1, 67.7, 13, 4.5, 2.5, 0);
