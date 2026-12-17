CREATE TABLE usuarios (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(160) NOT NULL UNIQUE,
    nombre VARCHAR(120) NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE ejercicios (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    medio_url VARCHAR(500),
    medio_tipo VARCHAR(20),
    usuario_id BIGINT REFERENCES usuarios(id) ON DELETE CASCADE,
    CONSTRAINT chk_ejercicios_medio_tipo CHECK (
        medio_tipo IS NULL OR medio_tipo IN ('GIF', 'VIDEO', 'IMAGEN')
    )
);

CREATE TABLE rutinas (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    usuario_id BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE rutina_ejercicios (
    id BIGSERIAL PRIMARY KEY,
    rutina_id BIGINT NOT NULL REFERENCES rutinas(id) ON DELETE CASCADE,
    ejercicio_id BIGINT NOT NULL REFERENCES ejercicios(id) ON DELETE RESTRICT,
    posicion INTEGER NOT NULL,
    series INTEGER NOT NULL,
    repeticiones INTEGER NOT NULL,
    peso_kg NUMERIC(6, 2),
    descanso_segundos INTEGER,
    notas VARCHAR(500),
    CONSTRAINT uq_rutina_ejercicios_posicion UNIQUE (rutina_id, posicion),
    CONSTRAINT chk_rutina_ejercicios_posicion CHECK (posicion > 0),
    CONSTRAINT chk_rutina_ejercicios_series CHECK (series > 0),
    CONSTRAINT chk_rutina_ejercicios_repeticiones CHECK (repeticiones > 0),
    CONSTRAINT chk_rutina_ejercicios_peso CHECK (peso_kg IS NULL OR peso_kg >= 0),
    CONSTRAINT chk_rutina_ejercicios_descanso CHECK (descanso_segundos IS NULL OR descanso_segundos >= 0)
);

CREATE INDEX idx_ejercicios_usuario_id ON ejercicios(usuario_id);
CREATE INDEX idx_rutinas_usuario_id ON rutinas(usuario_id);
CREATE INDEX idx_rutina_ejercicios_rutina_id ON rutina_ejercicios(rutina_id);
CREATE INDEX idx_rutina_ejercicios_ejercicio_id ON rutina_ejercicios(ejercicio_id);
