-- Local: el edificio o sede que tiene los pisos (Local › Piso › Almacén › Estante › Nivel).
INSERT INTO location_type (code, name) VALUES ('LOCAL', 'Local') ON CONFLICT (code) DO NOTHING;
