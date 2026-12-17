INSERT INTO usuarios (id, email, nombre)
VALUES (1, 'demo@gimnasio.local', 'Usuario Demo');

SELECT setval(pg_get_serial_sequence('usuarios', 'id'), (SELECT MAX(id) FROM usuarios));

INSERT INTO ejercicios (nombre, medio_url, medio_tipo, usuario_id)
VALUES
    ('Press de banca', NULL, NULL, NULL),
    ('Sentadilla con barra', NULL, NULL, NULL),
    ('Remo con barra', NULL, NULL, NULL);
