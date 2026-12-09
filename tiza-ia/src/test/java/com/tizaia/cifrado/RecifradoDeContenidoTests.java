package com.tizaia.cifrado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recifrado;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "tiza.cifrado.clave=clave-nueva-de-prueba-con-mas-de-32-caracteres",
        "tiza.cifrado.claves-anteriores=clave-vieja-de-prueba-con-mas-de-32-caracteres",
        "tiza.cifrado.recifrar=true"})
class RecifradoDeContenidoTests {
    private static final String SAL = "5c0744940b5c369b";
    private static final String VIEJA = "clave-vieja-de-prueba-con-mas-de-32-caracteres";

    @Autowired
    private RecifradoDeContenido recifrado;
    @Autowired
    private CifradorDeTexto cifrador;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID crearConversacion(String tituloGuardado, String contenidoGuardado) {
        UUID usuario = UUID.randomUUID();
        UUID conversacion = UUID.randomUUID();
        jdbc.update("INSERT INTO usuario (id, sub, nombre, rol, creado, estado) VALUES (?, ?, 'Persona Prueba', 'USUARIO', ?, 'ACTIVA')",
                usuario, "sub|" + usuario, java.sql.Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO conversacion (id, usuario_id, titulo, creada, actualizada) VALUES (?, ?, ?, ?, ?)",
                conversacion, usuario, tituloGuardado, java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO mensaje (id, conversacion_id, autor, contenido, creado) VALUES (?, ?, 'USUARIO', ?, ?)",
                UUID.randomUUID(), conversacion, contenidoGuardado, java.sql.Timestamp.from(Instant.now()));
        return conversacion;
    }

    @Test
    @DisplayName("Lo cifrado con la clave vieja, lo guardado en claro y lo de la primera versión pasan a la clave vigente")
    void recifraTodo() {
        CifradorDeTexto viejo = new CifradorDeTexto(VIEJA, SAL);
        UUID conClaveVieja = crearConversacion(viejo.cifrar("Título viejo"), viejo.cifrar("Mensaje cifrado con la clave vieja"));
        UUID enClaro = crearConversacion("Título en claro", "Mensaje en claro");

        long titulos = recifrado.recifrarTitulos();
        long mensajes = recifrado.recifrarMensajes();

        assertThat(titulos).isGreaterThanOrEqualTo(2);
        assertThat(mensajes).isGreaterThanOrEqualTo(2);
        for (UUID id : new UUID[] {conClaveVieja, enClaro}) {
            String titulo = jdbc.queryForObject("SELECT titulo FROM conversacion WHERE id = ?", String.class, id);
            String contenido = jdbc.queryForObject("SELECT contenido FROM mensaje WHERE conversacion_id = ?", String.class, id);
            assertThat(titulo).startsWith(cifrador.prefijoVigente());
            assertThat(contenido).startsWith(cifrador.prefijoVigente());
        }
        assertThat(cifrador.descifrar(jdbc.queryForObject("SELECT contenido FROM mensaje WHERE conversacion_id = ?", String.class, conClaveVieja)))
                .isEqualTo("Mensaje cifrado con la clave vieja");
        assertThat(cifrador.descifrar(jdbc.queryForObject("SELECT titulo FROM conversacion WHERE id = ?", String.class, enClaro)))
                .isEqualTo("Título en claro");
    }

    @Test
    @DisplayName("Repetir el recifrado no cambia nada (ya no hay pendientes)")
    void esRepetible() {
        crearConversacion(cifrador.cifrar("ya vigente"), cifrador.cifrar("ya vigente"));
        recifrado.recifrarTitulos();
        recifrado.recifrarMensajes();
        assertThat(recifrado.recifrarTitulos()).isZero();
        assertThat(recifrado.recifrarMensajes()).isZero();
    }

    @Test
    @DisplayName("Si falta la clave con la que se cifró algo, el recifrado falla y no deja el contenido a medias")
    void fallaSiFaltaUnaClave() {
        String ajeno = new CifradorDeTexto("clave-ajena-que-no-esta-configurada-123456", SAL).cifrar("no se puede leer");
        UUID id = crearConversacion("Título", ajeno);
        assertThatThrownBy(() -> recifrado.recifrarMensajes()).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT contenido FROM mensaje WHERE conversacion_id = ?", String.class, id)).isEqualTo(ajeno);
        jdbc.update("DELETE FROM mensaje WHERE conversacion_id = ?", id);
    }
}
