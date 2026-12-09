package com.tizaia.ia;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(PropiedadesIa.class)
public class ConfiguracionIa {
    private static final Duration TIEMPO_CONEXION = Duration.ofSeconds(5);

    @Bean
    ClienteIA clienteIa(PropiedadesIa propiedades) {
        String proveedor = propiedades.proveedor();
        if (PropiedadesIa.PROVEEDOR_SIMULADO.equalsIgnoreCase(proveedor)) {
            return new ClienteIASimulado();
        }
        if (PropiedadesIa.PROVEEDOR_GEMINI.equalsIgnoreCase(proveedor)) {
            return crearGemini(propiedades.gemini());
        }
        throw new IllegalStateException(
                "tiza.ia.proveedor debe ser «simulado» o «gemini», pero es «" + proveedor + "»");
    }

    static ClienteGemini crearGemini(PropiedadesIa.Gemini gemini) {
        if (gemini == null || vacio(gemini.urlBase()) || vacio(gemini.modelo()) || vacio(gemini.clave())) {
            throw new IllegalStateException(
                    "Con tiza.ia.proveedor=gemini hay que definir la URL base, el modelo (GEMINI_MODELO) "
                            + "y la clave (GEMINI_API_KEY) como variables de entorno");
        }
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIEMPO_CONEXION).build());
        fabrica.setReadTimeout(gemini.tiempoMaximo());
        RestClient cliente = RestClient.builder().baseUrl(gemini.urlBase()).requestFactory(fabrica).build();
        return new ClienteGemini(cliente, gemini);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
