package com.tizaia.ia;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("tiza.ia")
public record PropiedadesIa(@DefaultValue("simulado") String proveedor, Gemini gemini) {
    public static final String PROVEEDOR_SIMULADO = "simulado";
    public static final String PROVEEDOR_GEMINI = "gemini";

    public record Gemini(String urlBase, String modelo, String clave,
            @DefaultValue("30s") Duration tiempoMaximo) {
        /** Evita que la clave aparezca si el objeto se imprime o se registra. */
        @Override
        public String toString() {
            return "Gemini[urlBase=" + urlBase + ", modelo=" + modelo + ", clave="
                    + (clave == null || clave.isBlank() ? "(sin definir)" : "(oculta)")
                    + ", tiempoMaximo=" + tiempoMaximo + "]";
        }
    }
}
