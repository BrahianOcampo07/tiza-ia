-- Gestión del historial: archivar conversaciones y eliminarlas de forma permanente.
-- 1) Una conversación archivada sale del historial principal, pero se conserva y puede restaurarse.
ALTER TABLE conversacion ADD COLUMN archivada BOOLEAN DEFAULT FALSE NOT NULL;
CREATE INDEX idx_conversacion_usuario_archivada ON conversacion (usuario_id, archivada, actualizada);

-- 2) El cupo de consultas del plan ya no se deduce de los mensajes guardados: si lo hiciera, borrar una
--    conversación devolvería consultas gastadas. Cada consulta admitida deja un registro mínimo (sin
--    contenido) que sobrevive a la eliminación de la conversación y se borra solo con la cuenta.
CREATE TABLE consulta_consumida (
    id         UUID                     NOT NULL PRIMARY KEY,
    usuario_id UUID                     NOT NULL REFERENCES usuario (id),
    creada     TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_consulta_consumida_usuario ON consulta_consumida (usuario_id, creada);

-- Las consultas ya enviadas se cuentan desde sus mensajes, para que el cupo no se reinicie.
INSERT INTO consulta_consumida (id, usuario_id, creada)
SELECT m.id, c.usuario_id, m.creado
FROM mensaje m
JOIN conversacion c ON c.id = m.conversacion_id
WHERE m.autor = 'USUARIO';
