package com.tizaia.api;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Ordenación por columnas de una lista de lista blanca: el cliente solo elige un nombre de columna conocido y «asc»/«desc»;
 * un valor desconocido se ignora y se usa el orden por defecto (nunca se interpreta como expresión).
 */
public final class Ordenacion {
    private static final Collator COLATOR = Collator.getInstance(Locale.forLanguageTag("es-CO"));

    private Ordenacion() {
    }

    /** Comparador de texto sin distinguir mayúsculas ni tildes, con nulos al final. */
    public static <T> Comparator<T> texto(Function<T, String> extractor) {
        return Comparator.comparing(extractor, Comparator.nullsLast((a, b) -> COLATOR.compare(a, b)));
    }

    public static <T, U extends Comparable<? super U>> Comparator<T> por(Function<T, U> extractor) {
        return Comparator.comparing(extractor, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    public static String columna(Map<String, ?> columnas, String porDefecto, String pedida) {
        return pedida != null && columnas.containsKey(pedida) ? pedida : porDefecto; // Map.of lanza NPE con null: se comprueba antes
    }

    public static String direccion(String pedida, String porDefecto) {
        return "asc".equals(pedida) || "desc".equals(pedida) ? pedida : porDefecto;
    }

    /** Devuelve la lista ordenada (copia). Los nulos quedan al final en orden ascendente. */
    public static <T> List<T> ordenar(List<T> lista, Map<String, Comparator<T>> columnas, String columna, String direccion) {
        Comparator<T> comparador = columnas.get(columna);
        if ("desc".equals(direccion)) {
            comparador = comparador.reversed();
        }
        List<T> copia = new ArrayList<>(lista);
        copia.sort(comparador);
        return copia;
    }
}
