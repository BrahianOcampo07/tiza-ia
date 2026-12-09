package com.tizaia.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import com.tizaia.api.Ordenacion;
import com.tizaia.api.Pagina;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaginaTests {
    private static final List<Integer> NUMEROS = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13);

    @Test
    @DisplayName("La paginación recorta, ajusta una página fuera de rango y solo admite los tamaños permitidos")
    void recortaYAjusta() {
        Pagina<Integer> segunda = Pagina.de(NUMEROS, 2, 10, "n", "asc");
        assertThat(segunda.elementos()).containsExactly(11, 12, 13);
        assertThat(segunda.totalPaginas()).isEqualTo(2);
        assertThat(segunda.primero()).isEqualTo(11);
        assertThat(segunda.ultimo()).isEqualTo(13);
        assertThat(segunda.haySiguiente()).isFalse();
        assertThat(Pagina.de(NUMEROS, 99, 10, "n", "asc").pagina()).isEqualTo(2);
        assertThat(Pagina.de(NUMEROS, -3, 10, "n", "asc").pagina()).isEqualTo(1);
        assertThat(Pagina.de(NUMEROS, 1, 7, "n", "asc").tamano()).isEqualTo(10);
        assertThat(Pagina.de(NUMEROS, 1, 25, "n", "asc").elementos()).hasSize(13);
        Pagina<Integer> vacia = Pagina.de(List.of(), 1, 10, "n", "asc");
        assertThat(vacia.total()).isZero();
        assertThat(vacia.primero()).isZero();
        assertThat(vacia.totalPaginas()).isEqualTo(1);
    }

    @Test
    @DisplayName("La ordenación usa solo columnas conocidas, ignora tildes y mayúsculas y deja los nulos al final")
    void ordenaPorListaBlanca() {
        record Fila(String nombre) { }
        Map<String, Comparator<Fila>> columnas = Map.of("nombre", Ordenacion.texto(Fila::nombre));
        List<Fila> filas = List.of(new Fila("Zoe"), new Fila(null), new Fila("álvaro"), new Fila("Beatriz"));
        assertThat(Ordenacion.ordenar(filas, columnas, "nombre", "asc")).extracting(Fila::nombre)
                .containsExactly("álvaro", "Beatriz", "Zoe", null);
        assertThat(Ordenacion.columna(columnas, "nombre", "nombre; DROP")).isEqualTo("nombre");
        assertThat(Ordenacion.direccion("lateral", "desc")).isEqualTo("desc");
    }
}
