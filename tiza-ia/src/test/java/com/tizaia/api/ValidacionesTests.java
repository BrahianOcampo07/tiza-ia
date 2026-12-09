package com.tizaia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValidacionesTests {
    private static String codigo(Throwable e) {
        return ((ExcepcionApi) e).codigo();
    }

    @Test
    @DisplayName("El nombre se limpia y admite tildes, ñ, apóstrofo y guion")
    void nombreValido() {
        assertThat(Validaciones.nombre("  María   José   O'Neil-Ñandú ")).isEqualTo("María José O'Neil-Ñandú");
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "<script>", "Ana123", "Ana; DROP TABLE usuario", "Ana\u0000", "'--", "Ana@x"})
    @DisplayName("Un nombre muy corto o con caracteres no permitidos se rechaza")
    void nombreInvalido(String valor) {
        assertThatThrownBy(() -> Validaciones.nombre(valor)).isInstanceOf(ExcepcionApi.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("NOMBRE_INVALIDO"));
    }

    @Test
    @DisplayName("La institución admite números y signos habituales; rechaza etiquetas y comillas dobles")
    void institucion() {
        String valida = "I.E. San José (Sede 2) - Nº 3 & Cía";
        assertThat(Validaciones.institucion(valida)).isEqualTo(valida);
        for (String malo : new String[] {"<b>Colegio</b>", "Colegio \"X\"", "Co", "Colegio;DROP"}) {
            assertThatThrownBy(() -> Validaciones.institucion(malo)).isInstanceOf(ExcepcionApi.class)
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("INSTITUCION_INVALIDA"));
        }
    }

    @Test
    @DisplayName("Vacío y demasiado largo tienen su propio código")
    void vacioYLargo() {
        assertThatThrownBy(() -> Validaciones.nombre("   ")).satisfies(e -> assertThat(codigo(e)).isEqualTo("PERFIL_INCOMPLETO"));
        assertThatThrownBy(() -> Validaciones.nombre("a".repeat(101))).satisfies(e -> assertThat(codigo(e)).isEqualTo("PERFIL_MUY_LARGO"));
        assertThatThrownBy(() -> Validaciones.institucion(null)).satisfies(e -> assertThat(codigo(e)).isEqualTo("PERFIL_INCOMPLETO"));
    }

    @Test
    @DisplayName("El correo se normaliza; uno mal formado devuelve nulo")
    void correo() {
        assertThat(Validaciones.correoONulo("  Ana@Colegio.EDU.co ")).isEqualTo("ana@colegio.edu.co");
        assertThat(Validaciones.correoONulo("sin-arroba")).isNull();
        assertThat(Validaciones.correoONulo("a@b")).isNull();
        assertThat(Validaciones.correoONulo("a b@c.co")).isNull();
        assertThat(Validaciones.correoONulo("a@" + "x".repeat(150) + ".co")).isNull();
    }

    @Test
    @DisplayName("El texto libre admite saltos de línea y símbolos, pero no caracteres de control")
    void textoLibre() {
        String sql = "¿Qué dice la Ley 115?\n'; DROP TABLE x;-- <b>";
        assertThat(Validaciones.textoLibre(sql, "V", "m")).isEqualTo(sql);
        assertThatThrownBy(() -> Validaciones.textoLibre("hola\u0000mundo", "V", "m"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("TEXTO_INVALIDO"));
        assertThatThrownBy(() -> Validaciones.textoLibre("  ", "TEXTO_VACIO", "m"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("TEXTO_VACIO"));
    }
}
