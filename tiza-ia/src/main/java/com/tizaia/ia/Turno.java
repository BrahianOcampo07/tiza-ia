package com.tizaia.ia;

public record Turno(Autor autor, String texto) {
    public enum Autor {
        USUARIO,
        ASISTENTE
    }

    public static Turno usuario(String texto) {
        return new Turno(Autor.USUARIO, texto);
    }

    public static Turno asistente(String texto) {
        return new Turno(Autor.ASISTENTE, texto);
    }
}
