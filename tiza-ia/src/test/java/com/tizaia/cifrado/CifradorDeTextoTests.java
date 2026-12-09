package com.tizaia.cifrado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CifradorDeTextoTests {
    private static final String SAL = "5c0744940b5c369b";
    private static final String CLAVE = "clave-de-prueba-con-mas-de-32-caracteres!";

    @Test
    @DisplayName("RF-14: el texto cifrado no contiene el original y cada cifrado es distinto")
    void cifraConVectorAleatorio() {
        CifradorDeTexto c = new CifradorDeTexto(CLAVE, SAL);
        String a = c.cifrar("¿Puedo suspender a un estudiante?");
        String b = c.cifrar("¿Puedo suspender a un estudiante?");
        assertThat(a).startsWith("enc2:").doesNotContain("suspender").isNotEqualTo(b);
    }

    @Test
    @DisplayName("RF-15: se descifra el texto original, incluidos tildes y caracteres especiales")
    void descifraElOriginal() {
        CifradorDeTexto c = new CifradorDeTexto(CLAVE, SAL);
        String original = "Ñandú <b>& «normas»</b> 日本";
        assertThat(c.descifrar(c.cifrar(original))).isEqualTo(original);
    }

    @Test
    @DisplayName("Una clave distinta no puede descifrar")
    void claveDistintaFalla() {
        String guardado = new CifradorDeTexto(CLAVE, SAL).cifrar("secreto");
        CifradorDeTexto otro = new CifradorDeTexto("otra-clave-distinta-de-mas-de-32-caracteres", SAL);
        assertThatThrownBy(() -> otro.descifrar(guardado)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("El contenido antiguo sin prefijo se lee tal cual")
    void leeContenidoAntiguoEnClaro() {
        assertThat(new CifradorDeTexto(CLAVE, SAL).descifrar("texto antiguo")).isEqualTo("texto antiguo");
    }

    @Test
    @DisplayName("Sin clave no se cifra, pero se avisa; con contenido cifrado y sin clave se falla, no se devuelve basura")
    void sinClave() {
        CifradorDeTexto sin = new CifradorDeTexto("", SAL);
        assertThat(sin.activo()).isFalse();
        assertThat(sin.cifrar("hola")).isEqualTo("hola");
        String guardado = new CifradorDeTexto(CLAVE, SAL).cifrar("hola");
        assertThatThrownBy(() -> sin.descifrar(guardado)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Una clave demasiado corta se rechaza")
    void claveCorta() {
        assertThatThrownBy(() -> new CifradorDeTexto("corta", SAL)).isInstanceOf(IllegalStateException.class);
    }
}
