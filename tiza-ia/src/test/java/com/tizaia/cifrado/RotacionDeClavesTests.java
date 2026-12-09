package com.tizaia.cifrado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.encrypt.Encryptors;

class RotacionDeClavesTests {
    private static final String SAL = "5c0744940b5c369b";
    private static final String VIEJA = "clave-vieja-de-prueba-con-mas-de-32-caracteres";
    private static final String NUEVA = "clave-nueva-de-prueba-con-mas-de-32-caracteres";

    @Test
    @DisplayName("Lo cifrado con la clave vieja se lee con la nueva si la vieja figura como anterior")
    void leeConClaveAnterior() {
        String guardado = new CifradorDeTexto(VIEJA, SAL).cifrar("consulta reservada");
        CifradorDeTexto rotado = new CifradorDeTexto(NUEVA, SAL, VIEJA);
        assertThat(rotado.descifrar(guardado)).isEqualTo("consulta reservada");
    }

    @Test
    @DisplayName("Lo nuevo se cifra siempre con la clave vigente (su id va en el prefijo)")
    void cifraConLaVigente() {
        CifradorDeTexto rotado = new CifradorDeTexto(NUEVA, SAL, VIEJA);
        String nuevo = rotado.cifrar("otro texto");
        assertThat(nuevo).startsWith(rotado.prefijoVigente()).startsWith("enc2:" + CifradorDeTexto.identificador(NUEVA) + ":");
        assertThat(new CifradorDeTexto(NUEVA, SAL).descifrar(nuevo)).isEqualTo("otro texto");
    }

    @Test
    @DisplayName("Sin la clave vieja configurada, lo cifrado con ella falla con un mensaje claro (no devuelve basura)")
    void claveRetiradaSinRecifrar() {
        String guardado = new CifradorDeTexto(VIEJA, SAL).cifrar("texto");
        CifradorDeTexto soloNueva = new CifradorDeTexto(NUEVA, SAL);
        assertThatThrownBy(() -> soloNueva.descifrar(guardado)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TIZA_CLAVES_ANTERIORES");
    }

    @Test
    @DisplayName("Los valores de la primera versión (enc1, sin id) se leen con cualquiera de las claves conocidas")
    void leeFormatoInicial() {
        String sinId = "enc1:" + Encryptors.delux(VIEJA, SAL).encrypt("dato antiguo");
        assertThat(new CifradorDeTexto(NUEVA, SAL, VIEJA).descifrar(sinId)).isEqualTo("dato antiguo");
        assertThat(new CifradorDeTexto(VIEJA, SAL).descifrar(sinId)).isEqualTo("dato antiguo");
        assertThatThrownBy(() -> new CifradorDeTexto(NUEVA, SAL).descifrar(sinId)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("Una clave anterior demasiado corta se rechaza")
    void claveAnteriorCorta() {
        assertThatThrownBy(() -> new CifradorDeTexto(NUEVA, SAL, "corta")).isInstanceOf(IllegalStateException.class);
    }
}
