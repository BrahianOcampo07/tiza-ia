-- RF-05 (sin RAG): borradores de documentos para los planes que lo incluyan (RF-08, RF-12).
ALTER TABLE plan ADD COLUMN genera_documentos BOOLEAN DEFAULT FALSE NOT NULL;
UPDATE plan SET genera_documentos = TRUE WHERE nombre = 'Avanzado';
UPDATE plan SET descripcion = 'Mayor cupo y borradores de resoluciones, actas y respuestas a partir de tus casos.'
    WHERE nombre = 'Avanzado' AND descripcion = 'Mayor cupo y herramientas documentales (en evaluación: RAG y generación de documentos).';
UPDATE plan_beneficio SET texto = 'Borradores de resoluciones, actas y respuestas'
    WHERE texto = 'Consulta sobre documentos propios (RAG, en evaluación)';

CREATE TABLE tipo_documento (
    codigo VARCHAR(20) NOT NULL PRIMARY KEY
);
INSERT INTO tipo_documento (codigo) VALUES ('RESOLUCION'), ('ACTA'), ('RESPUESTA');

ALTER TABLE mensaje ADD COLUMN tipo_documento VARCHAR(20);
ALTER TABLE mensaje ADD CONSTRAINT fk_mensaje_tipo_documento FOREIGN KEY (tipo_documento) REFERENCES tipo_documento (codigo);
