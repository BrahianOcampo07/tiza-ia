package com.tizaia;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SecretosTests {
    private static final Pattern CLAVE_GOOGLE = Pattern.compile("AIza[0-9A-Za-z_\\-]{30,}");

    private static final List<String> TEXTOS_TEXTO = List.of(".java", ".properties", ".html", ".js", ".css", ".json", ".md");

    @Test
    @DisplayName("CP-03: el código fuente no contiene claves con forma de clave de Google")
    void sinClavesEnElCodigoFuente() throws IOException {
        for (Path archivo : archivosDe(Path.of("src"))) {
            assertThat(CLAVE_GOOGLE.matcher(Files.readString(archivo)).find())
                    .as("clave encontrada en %s", archivo).isFalse();
        }
    }

    @Test
    @DisplayName("CP-03: los recursos públicos (plantillas, JS, CSS) no mencionan la variable ni la cabecera de la clave")
    void elNavegadorNuncaRecibeLaClave() throws IOException {
        List<Path> publicos = new java.util.ArrayList<>();
        publicos.addAll(archivosDe(Path.of("src/main/resources/templates")));
        publicos.addAll(archivosDe(Path.of("src/main/resources/static")));
        assertThat(publicos).isNotEmpty();
        for (Path archivo : publicos) {
            String contenido = Files.readString(archivo);
            assertThat(contenido).as("%s", archivo)
                    .doesNotContain("GEMINI_API_KEY").doesNotContain("x-goog-api-key").doesNotContain("generativelanguage")
                    .doesNotContain("AUTH0_CLIENT_SECRET").doesNotContain("clienteSecreto");
        }
    }

    private static List<Path> archivosDe(Path raiz) throws IOException {
        try (Stream<Path> recorrido = Files.walk(raiz)) {
            return recorrido.filter(Files::isRegularFile)
                    .filter(p -> TEXTOS_TEXTO.stream().anyMatch(p.toString()::endsWith))
                    .toList();
        }
    }
}
