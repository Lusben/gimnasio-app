ALTER TABLE usuarios
    ADD COLUMN password_hash VARCHAR(255),
    ADD COLUMN rol VARCHAR(30) NOT NULL DEFAULT 'USER';

-- Unmatchable 60-character BCrypt-formatted sentinel so seeded users cannot log in unless explicitly configured in dev.
UPDATE usuarios
SET password_hash = '$2a$10$......................u..............................'
WHERE password_hash IS NULL;

ALTER TABLE usuarios
    ALTER COLUMN password_hash SET NOT NULL,
    ADD CONSTRAINT chk_usuarios_rol CHECK (rol IN ('USER', 'ADMIN'));
