INSERT INTO permission (code, description) VALUES
 ('asset:read','Consultar activos'), ('asset:write','Crear y editar activos'),
 ('location:read','Consultar ubicaciones'), ('location:manage','Administrar ubicaciones'),
 ('employee:read','Consultar personal'), ('employee:write','Administrar personal'),
 ('employee:document:read','Ver documento de identidad'),
 ('custody:deliver','Entregar herramientas'), ('custody:receive','Recibir devoluciones'),
 ('custody:transfer:authorize','Autorizar transferencias'),
 ('movement:read','Consultar movimientos'), ('movement:reverse','Revertir movimientos'),
 ('project:write','Administrar obras'), ('workorder:write','Administrar trabajos'),
 ('inspection:write','Registrar inspecciones'), ('maintenance:write','Registrar mantenimiento'),
 ('incident:report','Reportar daños o pérdidas'),
 ('audit:read','Consultar auditoría'),
 ('report:read','Ver reportes'), ('report:export','Exportar reportes'),
 ('user:manage','Administrar usuarios'), ('role:manage','Administrar roles'), ('settings:manage','Configuración');

INSERT INTO role (code, name) VALUES
 ('ADMIN','Administrador'), ('ALMACENERO','Almacenero'), ('AUDITOR','Auditor');

-- Administrador: todo
INSERT INTO role_permission SELECT r.id, p.id FROM role r CROSS JOIN permission p WHERE r.code = 'ADMIN';

-- Almacenero: operación diaria
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('asset:read','asset:write','location:read','location:manage','employee:read',
  'custody:deliver','custody:receive','custody:transfer:authorize','movement:read',
  'inspection:write','maintenance:write','incident:report','report:read','report:export')
 WHERE r.code = 'ALMACENERO';

-- Auditor: solo lectura
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('asset:read','location:read','employee:read','movement:read','audit:read','report:read','report:export')
 WHERE r.code = 'AUDITOR';

INSERT INTO location_type (code, name) VALUES
 ('SEDE','Sede'), ('ALMACEN','Almacén'), ('AMBIENTE','Ambiente'), ('CUARTO','Cuarto'), ('ALTILLO','Altillo'),
 ('PATIO','Patio'), ('ZONA','Zona'), ('ESTANTE','Estante'), ('RACK','Rack'), ('NIVEL','Nivel'),
 ('CASILLERO','Casillero'), ('POSICION','Posición'), ('DEPOSITO_OBRA','Depósito de obra'), ('OTRO','Otro');
