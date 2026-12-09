-- Fase 3: códigos legibles, permisos de lectura/solicitud/aprobación y unicidad de solicitudes activas.
CREATE SEQUENCE project_code_seq START 1;
CREATE SEQUENCE work_order_code_seq START 1;
ALTER TABLE project ALTER COLUMN code SET DEFAULT ('OBR-' || lpad(nextval('project_code_seq')::text, 4, '0'));
ALTER TABLE work_order ALTER COLUMN code SET DEFAULT ('TRB-' || lpad(nextval('work_order_code_seq')::text, 5, '0'));

-- Una herramienta concreta no puede estar pedida dos veces a la vez dentro del mismo trabajo.
CREATE UNIQUE INDEX uq_wo_asset_active ON work_order_asset (work_order_id, asset_id)
    WHERE asset_id IS NOT NULL AND status IN ('SOLICITADO','APROBADO','ENTREGADO');
CREATE INDEX idx_wo_asset_wo ON work_order_asset (work_order_id);
CREATE INDEX idx_work_order_project ON work_order (project_id);

INSERT INTO permission (code, description) VALUES
 ('project:read','Consultar obras'), ('workorder:read','Consultar trabajos'),
 ('workorder:request','Solicitar herramientas para un trabajo'), ('workorder:approve','Aprobar solicitudes de herramientas');

INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('project:read','workorder:read','workorder:request','workorder:approve') WHERE r.code = 'ADMIN';
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('project:read','workorder:read','workorder:request','workorder:approve') WHERE r.code = 'ALMACENERO';
INSERT INTO role_permission SELECT r.id, p.id FROM role r JOIN permission p ON p.code IN
 ('project:read','workorder:read') WHERE r.code = 'AUDITOR';
