-- Registro de auditoría de las acciones administrativas y de los accesos denegados al área de administración.
-- Solo se agregan filas (la aplicación no ofrece modificar ni borrar). Sin contenido de conversaciones (D10).
-- «actor_id» y «objetivo_id» no tienen clave foránea a propósito: el registro debe sobrevivir a la eliminación de la cuenta;
-- por eso también se guardan el correo del actor y una descripción corta del objetivo en el momento del hecho.
CREATE TABLE auditoria (
    id             UUID                     NOT NULL PRIMARY KEY,
    momento        TIMESTAMP WITH TIME ZONE NOT NULL,
    actor_id       UUID,
    actor_correo   VARCHAR(254),
    accion         VARCHAR(40)              NOT NULL,
    entidad        VARCHAR(20)              NOT NULL,
    objetivo_id    VARCHAR(64),
    objetivo       VARCHAR(200),
    detalle        VARCHAR(300),
    resultado      VARCHAR(10)              NOT NULL,
    CONSTRAINT ck_auditoria_resultado CHECK (resultado IN ('EXITO', 'DENEGADO'))
);
CREATE INDEX ix_auditoria_momento ON auditoria (momento DESC);
