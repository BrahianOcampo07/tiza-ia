package com.tizaia.web;

import com.tizaia.api.Pagina;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Enlaces de ordenación y paginación de una tabla, conservando los filtros vigentes. Se pasa a la plantilla como objeto del
 * modelo (y no como bean) porque Thymeleaf restringe el acceso a beans dentro de los fragmentos.
 */
public final class NavegacionTabla {
    private final String ruta;
    private final Map<String, String> filtros;
    private final Pagina<?> pagina;

    public NavegacionTabla(String ruta, Map<String, String> filtros, Pagina<?> pagina) {
        this.ruta = ruta;
        this.filtros = filtros;
        this.pagina = pagina;
    }

    public Pagina<?> getPagina() {
        return pagina;
    }

    public List<Integer> getTamanos() {
        return Pagina.TAMANOS;
    }

    /** Enlace de una cabecera ordenable: la primera pulsación ordena ascendente y las siguientes alternan el sentido. */
    public String columna(String columna) {
        Map<String, String> nuevos = new LinkedHashMap<>(filtros);
        nuevos.put("orden", columna);
        nuevos.put("dir", columna.equals(pagina.orden()) && !pagina.descendente() ? "desc" : "asc");
        nuevos.remove("pagina");
        return construir(nuevos);
    }

    /** Valor de «aria-sort» de la cabecera. */
    public String aria(String columna) {
        if (!columna.equals(pagina.orden())) {
            return "none";
        }
        return pagina.descendente() ? "descending" : "ascending";
    }

    public String irAPagina(int numero) {
        Map<String, String> nuevos = new LinkedHashMap<>(filtros);
        nuevos.put("pagina", String.valueOf(numero));
        return construir(nuevos);
    }

    public String conTamano(int tamano) {
        Map<String, String> nuevos = new LinkedHashMap<>(filtros);
        nuevos.put("tamano", String.valueOf(tamano));
        nuevos.remove("pagina");
        return construir(nuevos);
    }

    private String construir(Map<String, String> parametros) {
        StringBuilder url = new StringBuilder(ruta);
        char separador = '?';
        for (Map.Entry<String, String> e : parametros.entrySet()) {
            url.append(separador).append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
            separador = '&';
        }
        return url.toString();
    }
}
