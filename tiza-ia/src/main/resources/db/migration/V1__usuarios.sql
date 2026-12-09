-- F2: usuarios (RF-06, RF-08). No se guardan contraseñas ni datos de pago: la identidad la gestiona Auth0 (RNF-01, RNF-03).
CREATE TABLE usuario (
    id          UUID                     NOT NULL PRIMARY KEY,
    sub         VARCHAR(255)             NOT NULL UNIQUE,
    nombre      VARCHAR(100)             NOT NULL,
    correo      VARCHAR(254),
    institucion VARCHAR(150),
    rol         VARCHAR(20)              NOT NULL,
    creado      TIMESTAMP WITH TIME ZONE NOT NULL
);
