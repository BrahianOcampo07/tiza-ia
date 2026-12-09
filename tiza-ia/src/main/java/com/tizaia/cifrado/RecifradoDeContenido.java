package com.tizaia.cifrado;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rotación de la clave de cifrado (RF-14): vuelve a cifrar con la clave vigente todo lo que sigue cifrado con una
 * clave anterior (o guardado en claro). Se ejecuta una sola vez al arrancar cuando {@code TIZA_RECIFRAR=true}.
 *
 * <p>Procedimiento: (1) pasar la clave vieja a {@code TIZA_CLAVES_ANTERIORES} y definir la nueva en
 * {@code TIZA_CLAVE_CIFRADO}; (2) arrancar con {@code TIZA_RECIFRAR=true}; (3) con el registro confirmando que no
 * quedan pendientes, retirar la clave vieja y la variable {@code TIZA_RECIFRAR}.
 *
 * <p>Opera sobre las columnas tal como están guardadas (sin pasar por el convertidor de JPA) y con consultas
 * parametrizadas fijas: es el único código de la aplicación que usa {@link JdbcTemplate}, a propósito, y la prueba
 * de inyección SQL lo tiene como única excepción. Cada lote es una transacción: si algo falla no queda a medias.
 */
@Component
@ConditionalOnProperty(name = "tiza.cifrado.recifrar", havingValue = "true")
public class RecifradoDeContenido implements ApplicationRunner {
    private static final Logger registro = LoggerFactory.getLogger(RecifradoDeContenido.class);
    private static final int LOTE = 200;

    private final CifradorDeTexto cifrador;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccion;

    public RecifradoDeContenido(CifradorDeTexto cifrador, JdbcTemplate jdbc, TransactionTemplate transaccion) {
        this.cifrador = cifrador;
        this.jdbc = jdbc;
        this.transaccion = transaccion;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        long titulos = recifrarTitulos();
        long mensajes = recifrarMensajes();
        registro.info("Recifrado terminado: {} títulos y {} mensajes pasaron a la clave vigente. "
                + "Si no quedan pendientes, retira la clave anterior y TIZA_RECIFRAR.", titulos, mensajes);
    }

    public long recifrarTitulos() {
        exigirClave();
        long total = 0;
        List<Map<String, Object>> lote;
        do {
            List<Map<String, Object>> actual = jdbc.queryForList("SELECT id, titulo FROM conversacion WHERE titulo NOT LIKE ? LIMIT ?",
                    cifrador.prefijoVigente() + "%", LOTE);
            lote = actual;
            transaccion.executeWithoutResult(estado -> {
                for (Map<String, Object> fila : actual) {
                    jdbc.update("UPDATE conversacion SET titulo = ? WHERE id = ?",
                            nuevoValor((String) fila.get("titulo")), fila.get("id"));
                }
            });
            total += lote.size();
        } while (!lote.isEmpty());
        return total;
    }

    public long recifrarMensajes() {
        exigirClave();
        long total = 0;
        List<Map<String, Object>> lote;
        do {
            List<Map<String, Object>> actual = jdbc.queryForList("SELECT id, contenido FROM mensaje WHERE contenido NOT LIKE ? LIMIT ?",
                    cifrador.prefijoVigente() + "%", LOTE);
            lote = actual;
            transaccion.executeWithoutResult(estado -> {
                for (Map<String, Object> fila : actual) {
                    jdbc.update("UPDATE mensaje SET contenido = ? WHERE id = ?",
                            nuevoValor((String) fila.get("contenido")), fila.get("id"));
                }
            });
            total += lote.size();
        } while (!lote.isEmpty());
        return total;
    }

    private String nuevoValor(String guardado) {
        return cifrador.cifrar(cifrador.descifrar(guardado));
    }

    private void exigirClave() {
        if (!cifrador.activo()) {
            throw new IllegalStateException("No se puede recifrar sin TIZA_CLAVE_CIFRADO.");
        }
    }
}
