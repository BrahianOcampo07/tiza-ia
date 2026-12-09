package com.tizaia.conversaciones;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.api.Validaciones;
import com.tizaia.conversaciones.Contratos.DetalleConversacion;
import com.tizaia.conversaciones.Contratos.MensajeVista;
import com.tizaia.conversaciones.Contratos.RespuestaMensaje;
import com.tizaia.conversaciones.Contratos.OcupacionContexto;
import com.tizaia.conversaciones.Contratos.ResumenConversacion;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.Cancelacion;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.ErrorIa;
import com.tizaia.ia.Instrucciones;
import com.tizaia.ia.RespuestaIa;
import com.tizaia.ia.Turno;
import com.tizaia.suscripciones.ServicioSuscripciones;
import com.tizaia.tokens.ServicioTokens;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Conversaciones de un usuario (RF-03, RF-04). Toda operación recibe al usuario autenticado y busca
 * por propietario: una conversación ajena es indistinguible de una inexistente (404) y nunca se lee
 * con un identificador que envíe el cliente sin comprobar de quién es (RNF-04).
 *
 * <p>No es transaccional en conjunto a propósito: el mensaje del usuario se guarda (con la admisión por plan) en
 * su propia transacción antes de consultar a la IA, de modo que un fallo del proveedor no pierda la consulta ni
 * mantenga bloqueada la fila del usuario durante la llamada externa.
 */
@Service
public class ServicioConversaciones {
    /** Límite provisional de longitud de una consulta; el valor real se mide en F1 (D12). */
    public static final int LONGITUD_MAXIMA = 2000;

    static final int LONGITUD_MAXIMA_RESPUESTA = 20_000;
    static final int LONGITUD_MAXIMA_INDICACIONES = 500;
    private static final int LONGITUD_TITULO = 48;
    public static final int LONGITUD_MAXIMA_TITULO = 80;

    private final RepositorioConversaciones conversaciones;
    private final RepositorioMensajes mensajes;
    private final ClienteIA clienteIa;
    private final LimitadorFrecuencia limitador;
    private final PropiedadesConversaciones propiedades;
    private final ServicioSuscripciones suscripciones;
    private final TransactionTemplate transaccion;
    private final ServicioConsumo consumo;
    private final ServicioContexto contexto;
    private final ServicioTokens tokens;

    public ServicioConversaciones(RepositorioConversaciones conversaciones, RepositorioMensajes mensajes,
            ClienteIA clienteIa, LimitadorFrecuencia limitador, PropiedadesConversaciones propiedades,
            ServicioSuscripciones suscripciones, TransactionTemplate transaccion, ServicioConsumo consumo,
            ServicioContexto contexto, ServicioTokens tokens) {
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.clienteIa = clienteIa;
        this.limitador = limitador;
        this.propiedades = propiedades;
        this.suscripciones = suscripciones;
        this.transaccion = transaccion;
        this.consumo = consumo;
        this.contexto = contexto;
        this.tokens = tokens;
    }

    public List<ResumenConversacion> listar(Usuario usuario) {
        return resumenes(usuario, false);
    }

    public List<ResumenConversacion> listarArchivadas(Usuario usuario) {
        return resumenes(usuario, true);
    }

    private List<ResumenConversacion> resumenes(Usuario usuario, boolean archivadas) {
        return conversaciones.findByUsuarioIdAndArchivadaOrderByActualizadaDesc(usuario.id(), archivadas).stream()
                .map(c -> new ResumenConversacion(c.id(), c.titulo(), c.actualizada()))
                .toList();
    }

    /** Oculta la conversación del historial principal; sigue disponible en las archivadas. Es idempotente. */
    public void archivar(Usuario usuario, String idTexto) {
        cambiarArchivo(usuario, idTexto, true);
    }

    /** Cambia el nombre de la conversación. No cuenta como actividad: conserva su lugar cronológico. Solo la persona propietaria. */
    public String renombrar(Usuario usuario, String idTexto, String titulo) {
        String limpio = Validaciones.limpiar(Validaciones.textoLibre(titulo, "TITULO_VACIO", "Escribe un nombre para la conversación."));
        if (limpio.length() > LONGITUD_MAXIMA_TITULO) {
            throw Validaciones.invalido("TITULO_LARGO", "El nombre admite hasta " + LONGITUD_MAXIMA_TITULO + " caracteres.");
        }
        Conversacion c = propia(usuario, idTexto);
        c.renombrar(limpio);
        conversaciones.save(c);
        return limpio;
    }

    public void restaurar(Usuario usuario, String idTexto) {
        cambiarArchivo(usuario, idTexto, false);
    }

    private void cambiarArchivo(Usuario usuario, String idTexto, boolean archivada) {
        Conversacion c = propia(usuario, idTexto);
        c.archivar(archivada);
        conversaciones.save(c);
    }

    /**
     * Elimina de forma permanente la conversación y todos sus mensajes. Solo si es del usuario (si no, 404). El
     * cupo del plan no se devuelve: el consumo se registra aparte.
     */
    public void eliminar(Usuario usuario, String idTexto) {
        Conversacion c = propia(usuario, idTexto);
        transaccion.executeWithoutResult(estado -> {
            mensajes.deleteByConversacionId(c.id());
            conversaciones.delete(c);
        });
    }

    public DetalleConversacion detalle(Usuario usuario, String idTexto) {
        Conversacion c = propia(usuario, idTexto);
        List<MensajeVista> lista = mensajes.findByConversacionIdOrderByOrden(c.id()).stream()
                .map(MensajeVista::de)
                .toList();
        return new DetalleConversacion(c.id(), c.titulo(), c.archivada(), lista, contexto.ocupacion(c));
    }

    /**
     * Crea la conversación con su primera consulta. La admisión (cuenta activa, plan vigente y cupo) y el
     * guardado de la consulta ocurren en UNA transacción con el usuario bloqueado: dos peticiones simultáneas
     * no pueden superar el límite del plan. Si la admisión falla no queda ninguna conversación.
     */
    public RespuestaMensaje crear(Usuario usuario, String texto) {
        Admitida admitida = prepararCrear(usuario, texto);
        try {
            return responder(admitida.conversacion(), admitida.reserva());
        } catch (ExcepcionApi e) {
            throw e.conIdConversacion(admitida.conversacion().id());
        }
    }

    Admitida prepararCrear(Usuario usuario, String texto) {
        validar(texto);
        limitador.exigirDisponible(usuario.id());
        return transaccion.execute(estado -> {
            UUID reserva = suscripciones.admitirConsulta(usuario.id());
            consumo.registrar(usuario.id());
            Conversacion nueva = conversaciones.save(new Conversacion(usuario.id(), titularDesde(texto)));
            agregar(nueva, AutorMensaje.USUARIO, texto);
            return new Admitida(nueva, reserva, null);
        });
    }

    record Admitida(Conversacion conversacion, UUID reserva, TipoDocumento documento) {
        String instruccion() {
            return documento == null ? Instrucciones.SISTEMA : Instrucciones.documento(documento.etiqueta(), documento.estructura());
        }
    }

    /**
     * Pide un borrador a partir del caso (RF-05). Solo para planes que lo incluyan (RF-08), comprobado en el servidor. La
     * petición queda en la conversación como un mensaje más, así que consume cupo, se cifra y se aísla igual que cualquiera.
     */
    Admitida prepararDocumento(Usuario usuario, String idTexto, String tipoTexto, String indicaciones) {
        TipoDocumento tipo = tipoDe(tipoTexto);
        String extra = indicaciones == null ? "" : indicaciones.strip();
        if (!extra.isEmpty()) {
            Validaciones.textoLibre(extra, "INDICACIONES_INVALIDAS", "Revisa las indicaciones.");
            if (extra.length() > LONGITUD_MAXIMA_INDICACIONES) {
                throw Validaciones.invalido("INDICACIONES_LARGAS",
                        "Las indicaciones admiten hasta " + LONGITUD_MAXIMA_INDICACIONES + " caracteres.");
            }
        }
        Conversacion c = propia(usuario, idTexto);
        exigirNoArchivada(c);
        suscripciones.exigirGeneracionDeDocumentos(usuario.id());
        limitador.exigirDisponible(usuario.id());
        String peticion = "Genera un borrador de «" + tipo.etiqueta() + "» a partir de este caso."
                + (extra.isEmpty() ? "" : "\n\nIndicaciones: " + extra);
        UUID reserva = transaccion.execute(estado -> {
            UUID apartados = suscripciones.admitirConsulta(usuario.id());
            consumo.registrar(usuario.id());
            mensajes.save(new Mensaje(c.id(), AutorMensaje.USUARIO, peticion, false, tipo));
            c.registrarActividad();
            conversaciones.save(c);
            return apartados;
        });
        return new Admitida(c, reserva, tipo);
    }

    private static TipoDocumento tipoDe(String texto) {
        for (TipoDocumento tipo : TipoDocumento.values()) {
            if (tipo.name().equals(texto)) {
                return tipo;
            }
        }
        throw Validaciones.invalido("TIPO_DOCUMENTO_INVALIDO", "Elige el tipo de documento.");
    }

    public RespuestaMensaje enviar(Usuario usuario, String idTexto, String texto) {
        Admitida admitida = prepararEnviar(usuario, idTexto, texto);
        return responder(admitida.conversacion(), admitida.reserva());
    }

    Admitida prepararEnviar(Usuario usuario, String idTexto, String texto) {
        validar(texto);
        Conversacion c = propia(usuario, idTexto);
        exigirNoArchivada(c);
        limitador.exigirDisponible(usuario.id());
        UUID reserva = transaccion.execute(estado -> {
            UUID apartados = suscripciones.admitirConsulta(usuario.id());
            consumo.registrar(usuario.id());
            agregar(c, AutorMensaje.USUARIO, texto);
            return apartados;
        });
        return new Admitida(c, reserva, null);
    }

    Admitida prepararResponder(Usuario usuario, String idTexto) {
        Conversacion c = propia(usuario, idTexto);
        exigirNoArchivada(c);
        List<Mensaje> ultimos = mensajes.findByConversacionIdOrderByOrdenDesc(c.id(), PageRequest.of(0, 1));
        if (ultimos.isEmpty() || ultimos.get(0).autor() != AutorMensaje.USUARIO) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "NADA_QUE_RESPONDER", "La última consulta ya tiene respuesta.");
        }
        TipoDocumento pendiente = ultimos.get(0).documento();
        if (pendiente != null) {
            suscripciones.exigirGeneracionDeDocumentos(usuario.id());
        }
        limitador.exigirDisponible(usuario.id());
        UUID reserva = transaccion.execute(estado -> suscripciones.admitirConsulta(usuario.id()));
        return new Admitida(c, reserva, pendiente);
    }

    private static void exigirNoArchivada(Conversacion c) {
        if (c.archivada()) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "CONVERSACION_ARCHIVADA",
                    "Esta conversación está archivada. Restáurala para continuar.");
        }
    }

    interface Emisor {
        void inicio(UUID idConversacion, String titulo);

        void fragmento(String texto);

        void fin(MensajeVista mensaje, String motivo, OcupacionContexto ocupacion);

        void error(ExcepcionApi error);
    }

    void generarEnFlujo(Admitida admitida, Emisor emisor) {
        Conversacion c = admitida.conversacion();
        UUID reserva = admitida.reserva();
        String instruccion = admitida.instruccion();
        StringBuilder acumulado = new StringBuilder();
        List<Turno> turnos = List.of();
        RespuestaIa respuesta = null;
        boolean detenida = false;
        ExcepcionApi fallo = null;
        try {
            emisor.inicio(c.id(), c.titulo());
            turnos = contexto.construir(c);
            respuesta = clienteIa.consultarEnFlujo(turnos, instruccion, fragmento -> {
                acumulado.append(fragmento);
                emisor.fragmento(fragmento); // lanza Cancelacion si la persona ya no está
            });
        } catch (Cancelacion x) {
            detenida = true;
        } catch (ErrorIa x) {
            fallo = aExcepcionApi(x);
        } catch (RuntimeException x) {
            tokens.liberar(reserva);
            throw x;
        }

        boolean completa = !detenida && fallo == null;
        String texto = (completa && respuesta != null && !respuesta.texto().isBlank() ? respuesta.texto() : acumulado.toString()).strip();
        if (texto.length() > LONGITUD_MAXIMA_RESPUESTA) {
            texto = texto.substring(0, LONGITUD_MAXIMA_RESPUESTA);
        }
        if (texto.isBlank()) {
            tokens.liberar(reserva);
            if (fallo != null) {
                emisor.error(fallo.conIdConversacion(c.id()));
            }
            return;
        }
        boolean interrumpida = !completa;
        String contenido = texto;
        List<Turno> enviados = turnos;
        RespuestaIa usada = respuesta != null && respuesta.tieneMetricas() && completa ? respuesta : RespuestaIa.sinMetricas(contenido);
        Mensaje guardada = transaccion.execute(estado -> {
            Mensaje m = mensajes.save(new Mensaje(c.id(), AutorMensaje.ASISTENTE, contenido, interrumpida, admitida.documento()));
            c.registrarActividad();
            conversaciones.save(c);
            tokens.liquidar(reserva, c.usuarioId(), c.id(), usada, enviados, instruccion);
            return m;
        });
        try {
            emisor.fin(MensajeVista.de(guardada),
                    completa ? null : (detenida ? "usuario" : "error"), contexto.ocupacion(c));
        } catch (Cancelacion x) {
            // la persona ya se fue: la respuesta quedó guardada igualmente
        }
    }

    private RespuestaMensaje responder(Conversacion c, UUID reserva) {
        List<Turno> turnos = List.of();
        RespuestaIa respuesta = null;
        boolean liquidada = false;
        try {
            turnos = contexto.construir(c);
            try {
                respuesta = clienteIa.consultarConUso(turnos, Instrucciones.SISTEMA);
            } catch (ErrorIa e) {
                throw aExcepcionApi(e);
            }
            String contenido = respuesta.texto().length() > LONGITUD_MAXIMA_RESPUESTA
                    ? respuesta.texto().substring(0, LONGITUD_MAXIMA_RESPUESTA) : respuesta.texto();
            List<Turno> enviados = turnos;
            RespuestaIa usada = respuesta;
            Mensaje guardada = transaccion.execute(estado -> {
                Mensaje m = agregar(c, AutorMensaje.ASISTENTE, contenido);
                tokens.liquidar(reserva, c.usuarioId(), c.id(), usada, enviados, Instrucciones.SISTEMA);
                return m;
            });
            liquidada = true;
            return new RespuestaMensaje(c.id(), MensajeVista.de(guardada));
        } finally {
            if (!liquidada) {
                if (respuesta != null) {
                    tokens.liquidar(reserva, c.usuarioId(), c.id(), respuesta, turnos, Instrucciones.SISTEMA);
                } else {
                    tokens.liberar(reserva);
                }
            }
        }
    }

    private Mensaje agregar(Conversacion c, AutorMensaje autor, String contenido) {
        Mensaje mensaje = mensajes.save(new Mensaje(c.id(), autor, contenido));
        c.registrarActividad();
        conversaciones.save(c);
        return mensaje;
    }

    private Conversacion propia(Usuario usuario, String idTexto) {
        try {
            return conversaciones.findByIdAndUsuarioId(UUID.fromString(idTexto), usuario.id())
                    .orElseThrow(ServicioConversaciones::noEncontrada);
        } catch (IllegalArgumentException e) {
            throw noEncontrada();
        }
    }

    private static ExcepcionApi noEncontrada() {
        return new ExcepcionApi(HttpStatus.NOT_FOUND, "CONVERSACION_NO_ENCONTRADA", "No encontramos esa conversación.");
    }

    private static void validar(String texto) {
        Validaciones.textoLibre(texto, "TEXTO_VACIO", "Escribe una consulta antes de enviar.");
        if (texto.length() > LONGITUD_MAXIMA) {
            throw new ExcepcionApi(HttpStatus.BAD_REQUEST, "TEXTO_MUY_LARGO",
                    "La consulta supera los " + LONGITUD_MAXIMA + " caracteres permitidos.");
        }
    }

    private static String titularDesde(String texto) {
        String limpio = texto.strip().replaceAll("\\s+", " ");
        return limpio.length() <= LONGITUD_TITULO ? limpio : limpio.substring(0, LONGITUD_TITULO - 1) + "…";
    }

    private static ExcepcionApi aExcepcionApi(ErrorIa e) {
        return switch (e.tipo()) {
            case NO_DISPONIBLE -> new ExcepcionApi(HttpStatus.BAD_GATEWAY, "IA_NO_DISPONIBLE",
                    "El asistente no está disponible en este momento. Tu consulta se conservó; intenta de nuevo.");
            case TIEMPO_AGOTADO -> new ExcepcionApi(HttpStatus.GATEWAY_TIMEOUT, "IA_TIEMPO_AGOTADO",
                    "El asistente tardó demasiado en responder. Tu consulta se conservó; intenta de nuevo.");
            case RESPUESTA_INVALIDA -> new ExcepcionApi(HttpStatus.BAD_GATEWAY, "IA_RESPUESTA_INVALIDA",
                    "El asistente no pudo responder a esta consulta. Reformúlala e intenta de nuevo.");
        };
    }
}
