package com.tizaia.api;

import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;

public final class Validaciones {
    private static final Pattern NOMBRE = Pattern.compile("^[\\p{L}\\p{M}][\\p{L}\\p{M} .'’-]*$");
    private static final Pattern INSTITUCION = Pattern.compile("^[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} .,'’&()/°ªº-]*$");
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\n\\r\\t]]");

    public static final int NOMBRE_MINIMO = 2;
    public static final int NOMBRE_MAXIMO = 100;
    public static final int INSTITUCION_MINIMA = 3;
    public static final int INSTITUCION_MAXIMA = 150;
    public static final int CORREO_MAXIMO = 150;

    private Validaciones() {
    }

    public static String limpiar(String texto) {
        return texto == null ? "" : texto.strip().replaceAll("\\s+", " ");
    }

    public static String nombre(String crudo) {
        String t = limpiar(crudo);
        if (t.isEmpty()) {
            throw error("PERFIL_INCOMPLETO", "Escribe tu nombre y el de tu institución educativa.");
        }
        if (t.length() > NOMBRE_MAXIMO) {
            throw error("PERFIL_MUY_LARGO", "El nombre admite hasta " + NOMBRE_MAXIMO + " caracteres.");
        }
        if (t.length() < NOMBRE_MINIMO || !NOMBRE.matcher(t).matches()) {
            throw error("NOMBRE_INVALIDO",
                    "El nombre debe tener al menos " + NOMBRE_MINIMO + " letras y solo puede incluir letras, espacios, punto, apóstrofo y guion.");
        }
        return t;
    }

    public static String institucion(String crudo) {
        String t = limpiar(crudo);
        if (t.isEmpty()) {
            throw error("PERFIL_INCOMPLETO", "Escribe tu nombre y el de tu institución educativa.");
        }
        if (t.length() > INSTITUCION_MAXIMA) {
            throw error("PERFIL_MUY_LARGO", "La institución admite hasta " + INSTITUCION_MAXIMA + " caracteres.");
        }
        if (t.length() < INSTITUCION_MINIMA || !INSTITUCION.matcher(t).matches()) {
            throw error("INSTITUCION_INVALIDA", "La institución debe tener al menos " + INSTITUCION_MINIMA
                    + " caracteres y solo puede incluir letras, números, espacios y . , ' & ( ) / -");
        }
        return t;
    }

    public static String correoONulo(String crudo) {
        String t = limpiar(crudo).toLowerCase(java.util.Locale.ROOT);
        return t.length() <= CORREO_MAXIMO && CORREO.matcher(t).matches() ? t : null;
    }

    public static boolean nombreOpcionalValido(String crudo) {
        String t = limpiar(crudo);
        return t.isEmpty() || (t.length() >= NOMBRE_MINIMO && t.length() <= NOMBRE_MAXIMO && NOMBRE.matcher(t).matches());
    }

    public static String textoLibre(String texto, String codigoVacio, String mensajeVacio) {
        if (texto == null || texto.isBlank()) {
            throw error(codigoVacio, mensajeVacio);
        }
        if (CONTROL.matcher(texto).find()) {
            throw error("TEXTO_INVALIDO", "El texto contiene caracteres no permitidos.");
        }
        return texto;
    }

    public static ExcepcionApi invalido(String codigo, String mensaje) {
        return error(codigo, mensaje);
    }

    private static ExcepcionApi error(String codigo, String mensaje) {
        return new ExcepcionApi(HttpStatus.BAD_REQUEST, codigo, mensaje);
    }
}
