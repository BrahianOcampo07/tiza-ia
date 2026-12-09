package com.tizaia.conversaciones;

import com.tizaia.conversaciones.Contratos.OcupacionContexto;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.ErrorIa;
import com.tizaia.ia.Instrucciones;
import com.tizaia.ia.RespuestaIa;
import com.tizaia.ia.Turno;
import com.tizaia.tokens.ServicioTokens;
import com.tizaia.tokens.Tokens;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
class ServicioContexto {
    private static final Logger registro = LoggerFactory.getLogger(ServicioContexto.class);
    private static final int RESUMEN_MAXIMO = 8_000;

    private final RepositorioMensajes mensajes;
    private final RepositorioConversaciones conversaciones;
    private final ClienteIA clienteIa;
    private final ServicioTokens tokens;
    private final PropiedadesContexto propiedades;

    ServicioContexto(RepositorioMensajes mensajes, RepositorioConversaciones conversaciones, ClienteIA clienteIa,
                     ServicioTokens tokens, PropiedadesContexto propiedades) {
        this.mensajes = mensajes;
        this.conversaciones = conversaciones;
        this.clienteIa = clienteIa;
        this.tokens = tokens;
        this.propiedades = propiedades;
    }

    List<Turno> construir(Conversacion c) {
        long presupuesto = presupuesto();
        List<Mensaje> pendientes = new ArrayList<>(
                mensajes.findByConversacionIdAndOrdenGreaterThanOrderByOrden(c.id(), c.resumenHasta()));
        if (superaUmbral(c.resumen(), pendientes, presupuesto) && pendientes.size() > propiedades.mensajesRecientes()
                && resumir(c, pendientes)) {
            pendientes = new ArrayList<>(mensajes.findByConversacionIdAndOrdenGreaterThanOrderByOrden(c.id(), c.resumenHasta()));
        }
        // Respaldo: si el resumen no bastó o no se pudo generar, se descartan los mensajes más antiguos antes que pasar del límite.
        while (pendientes.size() > 1 && estimar(c.resumen(), pendientes) > presupuesto) {
            pendientes.remove(0);
        }
        return aTurnos(c.resumen(), pendientes);
    }

    OcupacionContexto ocupacion(Conversacion c) {
        List<Mensaje> completos = mensajes.findByConversacionIdAndOrdenGreaterThanOrderByOrden(c.id(), c.resumenHasta());
        long total = presupuesto();
        long instrucciones = Tokens.estimar(Instrucciones.SISTEMA);
        long resumen = Tokens.estimar(c.resumen());
        long usados = estimar(c.resumen(), completos);
        return new OcupacionContexto((int) Math.min(100, Math.ceil(usados * 100.0 / total)),
                c.resumen() != null && !c.resumen().isBlank(), usados, total, instrucciones, resumen,
                usados - instrucciones - resumen, completos.size(),
                mensajes.countByConversacionId(c.id()) - completos.size(),
                (int) Math.round(propiedades.umbralResumen() * 100));
    }

    long presupuesto() {
        long configurado = propiedades.presupuestoTokens();
        OptionalInt modelo = clienteIa.limiteEntradaTokens();
        return modelo.isPresent() ? Math.min(configurado, (long) (modelo.getAsInt() * propiedades.margenModelo())) : configurado;
    }

    private boolean superaUmbral(String resumen, List<Mensaje> pendientes, long presupuesto) {
        return estimar(resumen, pendientes) > presupuesto * propiedades.umbralResumen();
    }

    private static long estimar(String resumen, List<Mensaje> pendientes) {
        return Tokens.estimar(Instrucciones.SISTEMA) + Tokens.estimar(resumen)
                + pendientes.stream().mapToLong(m -> Tokens.estimar(m.contenido())).sum();
    }

    private boolean resumir(Conversacion c, List<Mensaje> pendientes) {
        List<Mensaje> candidatos = pendientes.subList(0, pendientes.size() - propiedades.mensajesRecientes());
        Long ultimoOrden = candidatos.get(candidatos.size() - 1).orden();
        if (ultimoOrden == null) {
            return false;
        }
        StringBuilder transcripcion = new StringBuilder();
        if (c.resumen() != null && !c.resumen().isBlank()) {
            transcripcion.append("RESUMEN PREVIO:\n").append(c.resumen()).append("\n\n");
        }
        transcripcion.append("MENSAJES NUEVOS:\n");
        for (Mensaje m : candidatos) {
            transcripcion.append(m.autor() == AutorMensaje.USUARIO ? "Usuario: " : "Asistente: ")
                    .append(m.contenido()).append("\n\n");
        }
        List<Turno> turnos = List.of(Turno.usuario(transcripcion.toString()));
        try {
            RespuestaIa respuesta = clienteIa.consultarConUso(turnos, Instrucciones.RESUMEN);
            String texto = respuesta.texto().strip();
            if (texto.isEmpty()) {
                return false;
            }
            c.actualizarResumen(texto.length() > RESUMEN_MAXIMO ? texto.substring(0, RESUMEN_MAXIMO) : texto, ultimoOrden);
            conversaciones.save(c);
            tokens.registrarResumen(c.usuarioId(), c.id(), respuesta, turnos, Instrucciones.RESUMEN);
            return true;
        } catch (ErrorIa e) {
            registro.warn("No se pudo resumir el contexto de una conversación ({}); se recorta el contexto antiguo", e.tipo());
            return false;
        }
    }

    private static List<Turno> aTurnos(String resumen, List<Mensaje> pendientes) {
        List<Turno> turnos = new ArrayList<>();
        if (resumen != null && !resumen.isBlank()) {
            turnos.add(Turno.usuario("Resumen de la conversación hasta este punto (generado automáticamente a partir de "
                    + "los mensajes anteriores; conserva los hechos, las normas y los documentos citados):\n" + resumen));
        }
        for (Mensaje m : pendientes) {
            Turno.Autor autor = m.autor() == AutorMensaje.USUARIO ? Turno.Autor.USUARIO : Turno.Autor.ASISTENTE;
            if (turnos.isEmpty() && autor == Turno.Autor.ASISTENTE) {
                continue;
            }
            int ultimo = turnos.size() - 1;
            if (ultimo >= 0 && turnos.get(ultimo).autor() == autor) {
                turnos.set(ultimo, new Turno(autor, turnos.get(ultimo).texto() + "\n\n" + m.contenido()));
            } else {
                turnos.add(new Turno(autor, m.contenido()));
            }
        }
        return turnos;
    }
}
