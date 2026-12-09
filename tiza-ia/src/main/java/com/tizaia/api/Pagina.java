package com.tizaia.api;

import java.util.List;

/**
 * Una página de resultados con el orden aplicado. Las tablas de administración la usan para ordenar y paginar en el servidor.
 * El tamaño de página solo puede ser uno de {@link #TAMANOS}; una página fuera de rango se ajusta al rango válido.
 */
public record Pagina<T>(List<T> elementos, int pagina, int tamano, long total, int totalPaginas, String orden, String direccion) {
    public static final List<Integer> TAMANOS = List.of(10, 25, 50);

    public static int tamanoValido(Integer pedido) {
        return pedido != null && TAMANOS.contains(pedido) ? pedido : TAMANOS.get(0);
    }

    public static int paginaValida(Integer pedida, long total, int tamano) {
        int ultima = (int) Math.max(1, (total + tamano - 1) / tamano);
        return pedida == null ? 1 : Math.min(Math.max(pedida, 1), ultima);
    }

    /** Recorta una lista ya ordenada. */
    public static <T> Pagina<T> de(List<T> ordenada, Integer pagina, Integer tamano, String orden, String direccion) {
        int t = tamanoValido(tamano);
        int p = paginaValida(pagina, ordenada.size(), t);
        int desde = Math.min((p - 1) * t, ordenada.size());
        List<T> trozo = ordenada.subList(desde, Math.min(desde + t, ordenada.size()));
        return new Pagina<>(List.copyOf(trozo), p, t, ordenada.size(), totalPaginas(ordenada.size(), t), orden, direccion);
    }

    public static int totalPaginas(long total, int tamano) {
        return (int) Math.max(1, (total + tamano - 1) / tamano);
    }

    /** Número (desde 1) del primer elemento mostrado; 0 si no hay ninguno. */
    public long primero() {
        return total == 0 ? 0 : (long) (pagina - 1) * tamano + 1;
    }

    public long ultimo() {
        return total == 0 ? 0 : (long) (pagina - 1) * tamano + elementos.size();
    }

    public boolean hayAnterior() {
        return pagina > 1;
    }

    public boolean haySiguiente() {
        return pagina < totalPaginas;
    }

    public boolean descendente() {
        return "desc".equals(direccion);
    }
}
