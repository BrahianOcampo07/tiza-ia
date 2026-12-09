package com.tizaia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EstilosActualizadosTests {
    private static final Path CLI = Path.of("..", "herramientas-locales", "tailwind", "tailwindcss.exe");
    private static final Path TEMA = Path.of("src", "main", "resources", "static", "css", "tema.css");
    private static final Path GENERADO = Path.of("src", "main", "resources", "static", "css", "app.css");

    @TempDir
    Path temporal;

    @Test
    @DisplayName("T-34: app.css está actualizado respecto a tema.css, las plantillas y los scripts")
    void elCssGeneradoEstaActualizado() throws IOException, InterruptedException {
        assumeTrue(Files.isExecutable(CLI), "El CLI de Tailwind no está en herramientas-locales: prueba omitida");
        Path salida = temporal.resolve("app.css");

        Process proceso = new ProcessBuilder(CLI.toAbsolutePath().toString(), "-i", TEMA.toString(), "-o", salida.toString(), "--minify")
                .redirectErrorStream(true).start();
        assertThat(proceso.waitFor(60, TimeUnit.SECONDS)).as("el CLI terminó a tiempo").isTrue();
        assertThat(proceso.exitValue()).as("salida del CLI:%n%s", new String(proceso.getInputStream().readAllBytes())).isZero();

        assertThat(Files.readString(GENERADO)).as("app.css desactualizado: regenerarlo con el CLI de Tailwind (ver docs)")
                .isEqualTo(Files.readString(salida));
    }
}
