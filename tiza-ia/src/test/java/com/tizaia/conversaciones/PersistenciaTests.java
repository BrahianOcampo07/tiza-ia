package com.tizaia.conversaciones;

import static org.assertj.core.api.Assertions.assertThat;

import com.tizaia.TizaIaApplication;
import com.tizaia.conversaciones.Contratos.DetalleConversacion;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.cuentas.Usuario;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

class PersistenciaTests {
    @TempDir
    Path carpeta;

    private static DefaultOidcUser principal(String sub) {
        OidcIdToken token = OidcIdToken.withTokenValue("token-de-prueba").subject(sub).claim("name", "Persona de Prueba")
                .claim("email", "persistencia@ejemplo.invalid").claim("email_verified", true)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
    }

    private ConfigurableApplicationContext arrancar() {
        String archivo = carpeta.resolve("tiza-prueba").toString().replace('\\', '/');
        return SpringApplication.run(TizaIaApplication.class,
                "--spring.datasource.url=jdbc:h2:file:" + archivo + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
                "--server.port=0", "--server.address=127.0.0.1");
    }

    @Test
    @DisplayName("CP-07: tras reiniciar la aplicación, la conversación y su historial siguen ahí, solo para su dueño")
    void elHistorialSobreviveAUnReinicio() {
        String sub = "auth0|persistencia-" + UUID.randomUUID();
        String idConversacion;
        try (ConfigurableApplicationContext primera = arrancar()) {
            Usuario usuario = primera.getBean(ServicioUsuarios.class).actual(principal(sub));
            idConversacion = primera.getBean(ServicioConversaciones.class)
                    .crear(usuario, "Consulta que debe sobrevivir al reinicio").idConversacion().toString();
        }

        try (ConfigurableApplicationContext segunda = arrancar()) {
            Usuario mismo = segunda.getBean(ServicioUsuarios.class).actual(principal(sub));
            ServicioConversaciones servicio = segunda.getBean(ServicioConversaciones.class);

            DetalleConversacion detalle = servicio.detalle(mismo, idConversacion);
            assertThat(detalle.mensajes()).hasSize(2);
            assertThat(detalle.mensajes().get(0).contenido()).isEqualTo("Consulta que debe sobrevivir al reinicio");
            assertThat(detalle.mensajes().get(0).autor()).isEqualTo("USUARIO");
            assertThat(detalle.mensajes().get(1).autor()).isEqualTo("ASISTENTE");
            assertThat(servicio.listar(mismo)).extracting(Contratos.ResumenConversacion::titulo)
                    .contains("Consulta que debe sobrevivir al reinicio");

            Usuario otro = segunda.getBean(ServicioUsuarios.class).actual(principal("auth0|otro-" + UUID.randomUUID()));
            assertThat(servicio.listar(otro)).isEmpty();
        }
    }
}
