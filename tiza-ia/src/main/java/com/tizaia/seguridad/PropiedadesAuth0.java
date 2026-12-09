package com.tizaia.seguridad;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("tiza.auth0")
public record PropiedadesAuth0(String dominio, String clienteId, String clienteSecreto, String urlRetorno,
        @org.springframework.boot.context.properties.bind.DefaultValue("false") boolean loginDePruebas) {
    boolean configurado() {
        return noVacio(dominio) && noVacio(clienteId) && noVacio(clienteSecreto);
    }

    private static boolean noVacio(String valor) {
        return valor != null && !valor.isBlank();
    }

    /** Evita que el secreto aparezca si el objeto se imprime o se registra. */
    @Override
    public String toString() {
        return "PropiedadesAuth0[dominio=" + dominio + ", clienteId=" + clienteId + ", clienteSecreto="
                + (noVacio(clienteSecreto) ? "(oculto)" : "(sin definir)") + ", urlRetorno=" + urlRetorno + "]";
    }
}
