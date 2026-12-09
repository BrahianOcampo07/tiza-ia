package com.tizaia.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConfiguracionIaTests {
    private final ConfiguracionIa configuracion = new ConfiguracionIa();

    private static PropiedadesIa.Gemini gemini(String modelo, String clave) {
        return new PropiedadesIa.Gemini("https://proveedor.invalido/v1beta", modelo, clave, Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("Por defecto se usa la IA simulada, sin clave")
    void porDefectoEsSimulada() {
        assertThat(configuracion.clienteIa(new PropiedadesIa("simulado", null))).isInstanceOf(ClienteIASimulado.class);
    }

    @Test
    @DisplayName("Con proveedor gemini y configuración completa se crea el cliente de Gemini")
    void geminiConConfiguracionCompleta() {
        assertThat(configuracion.clienteIa(new PropiedadesIa("gemini", gemini("modelo", "clave"))))
                .isInstanceOf(ClienteGemini.class);
    }

    @Test
    @DisplayName("Con proveedor gemini, sin clave o sin modelo la aplicación no arranca")
    void geminiSinClaveONoModeloFalla() {
        assertThatThrownBy(() -> configuracion.clienteIa(new PropiedadesIa("gemini", gemini("modelo", ""))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GEMINI_API_KEY");
        assertThatThrownBy(() -> configuracion.clienteIa(new PropiedadesIa("gemini", gemini(" ", "clave"))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GEMINI_MODELO");
        assertThatThrownBy(() -> configuracion.clienteIa(new PropiedadesIa("gemini", null)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Un proveedor desconocido se rechaza")
    void proveedorDesconocido() {
        assertThatThrownBy(() -> configuracion.clienteIa(new PropiedadesIa("otro", null)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("simulado");
    }
}
