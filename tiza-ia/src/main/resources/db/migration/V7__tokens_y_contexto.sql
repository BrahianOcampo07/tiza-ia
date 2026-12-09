-- Cupo comercial por tokens y ventana de contexto con resumen progresivo.
-- 1) Cada plan define su cupo de tokens por periodo (entrada + salida que reporta el proveedor de IA).
ALTER TABLE plan ADD COLUMN limite_tokens BIGINT DEFAULT 100000 NOT NULL;
UPDATE plan SET limite_tokens = 100000 WHERE nombre = 'Gratuito';
UPDATE plan SET limite_tokens = 400000 WHERE nombre = 'Básico';
UPDATE plan SET limite_tokens = 2000000 WHERE nombre = 'Avanzado';
ALTER TABLE plan ADD CONSTRAINT ck_plan_tokens CHECK (limite_tokens > 0);

-- 2) Libro de movimientos de tokens (sin contenido de conversaciones). Catálogo de tipos con clave foránea, como en V4/V5.
--    RESERVA: tokens apartados mientras una consulta está en curso (evita superar el cupo con peticiones simultáneas);
--             al terminar la consulta pasa a CONSUMO con las cifras reales, o se borra si la consulta falla.
--    CONSUMO / RESUMEN: tokens gastados por una respuesta o por el resumen de contexto (entrada + salida).
--    ASIGNACION: tokens adicionales concedidos por un administrador para el ciclo en curso.
CREATE TABLE tipo_movimiento_tokens (
    codigo VARCHAR(20) NOT NULL PRIMARY KEY
);
INSERT INTO tipo_movimiento_tokens (codigo) VALUES ('RESERVA');
INSERT INTO tipo_movimiento_tokens (codigo) VALUES ('CONSUMO');
INSERT INTO tipo_movimiento_tokens (codigo) VALUES ('RESUMEN');
INSERT INTO tipo_movimiento_tokens (codigo) VALUES ('ASIGNACION');

-- «conversacion_id» no tiene clave foránea a propósito: el consumo sobrevive a que el usuario elimine la conversación
-- (igual que consulta_consumida en V6) y se borra solo junto con la cuenta.
CREATE TABLE movimiento_tokens (
    id              UUID                     NOT NULL PRIMARY KEY,
    usuario_id      UUID                     NOT NULL,
    conversacion_id UUID,
    tipo            VARCHAR(20)              NOT NULL,
    entrada         BIGINT                   NOT NULL DEFAULT 0,
    salida          BIGINT                   NOT NULL DEFAULT 0,
    total           BIGINT                   NOT NULL,
    estimado        BOOLEAN                  NOT NULL DEFAULT FALSE,
    modelo          VARCHAR(80),
    nota            VARCHAR(200),
    admin_id        UUID,
    creado          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_movimiento_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_movimiento_admin FOREIGN KEY (admin_id) REFERENCES usuario (id),
    CONSTRAINT fk_movimiento_tipo FOREIGN KEY (tipo) REFERENCES tipo_movimiento_tokens (codigo),
    CONSTRAINT ck_movimiento_cifras CHECK (entrada >= 0 AND salida >= 0 AND total >= 0)
);
CREATE INDEX idx_movimiento_usuario ON movimiento_tokens (usuario_id, creado);
CREATE INDEX idx_movimiento_creado ON movimiento_tokens (creado);
CREATE INDEX idx_movimiento_conversacion ON movimiento_tokens (conversacion_id);

-- 3) Resumen progresivo de la conversación. El historial original NO se toca: el resumen solo reemplaza, en el
--    contexto que se envía al modelo, a los mensajes con «orden» <= resumen_hasta. Va cifrado como el resto del contenido.
ALTER TABLE conversacion ADD COLUMN resumen VARCHAR(200000);
ALTER TABLE conversacion ADD COLUMN resumen_hasta BIGINT DEFAULT 0 NOT NULL;
