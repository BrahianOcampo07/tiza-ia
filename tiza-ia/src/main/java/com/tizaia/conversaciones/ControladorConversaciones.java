package com.tizaia.conversaciones;

import com.tizaia.conversaciones.Contratos.DetalleConversacion;
import com.tizaia.conversaciones.Contratos.MensajeVista;
import com.tizaia.conversaciones.Contratos.RespuestaMensaje;
import com.tizaia.conversaciones.Contratos.SolicitudDocumento;
import com.tizaia.conversaciones.Contratos.OcupacionContexto;
import com.tizaia.conversaciones.Contratos.ResumenConversacion;
import com.tizaia.conversaciones.Contratos.SolicitudMensaje;
import com.tizaia.conversaciones.Contratos.SolicitudTitulo;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.api.ExcepcionApi;
import com.tizaia.ia.Cancelacion;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversaciones")
public class ControladorConversaciones {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ServicioConversaciones servicio;
    private final ServicioUsuarios usuarios;

    public ControladorConversaciones(ServicioConversaciones servicio, ServicioUsuarios usuarios) {
        this.servicio = servicio;
        this.usuarios = usuarios;
    }

    @GetMapping
    public List<ResumenConversacion> listar(@AuthenticationPrincipal OidcUser principal) {
        return servicio.listar(usuarios.actual(principal));
    }

    @GetMapping("/archivadas")
    public List<ResumenConversacion> listarArchivadas(@AuthenticationPrincipal OidcUser principal) {
        return servicio.listarArchivadas(usuarios.actual(principal));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaMensaje crear(@AuthenticationPrincipal OidcUser principal, @RequestBody SolicitudMensaje solicitud) {
        return servicio.crear(usuarios.actual(principal), solicitud.texto());
    }

    @GetMapping("/{id}")
    public DetalleConversacion detalle(@AuthenticationPrincipal OidcUser principal, @PathVariable String id) {
        return servicio.detalle(usuarios.actual(principal), id);
    }

    @PostMapping("/{id}/mensajes")
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaMensaje enviar(@AuthenticationPrincipal OidcUser principal, @PathVariable String id,
            @RequestBody SolicitudMensaje solicitud) {
        return servicio.enviar(usuarios.actual(principal), id, solicitud.texto());
    }

    @PatchMapping("/{id}")
    public SolicitudTitulo renombrar(@AuthenticationPrincipal OidcUser principal, @PathVariable String id,
            @RequestBody SolicitudTitulo solicitud) {
        return new SolicitudTitulo(servicio.renombrar(usuarios.actual(principal), id, solicitud.titulo()));
    }

    @PostMapping("/{id}/archivar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archivar(@AuthenticationPrincipal OidcUser principal, @PathVariable String id) {
        servicio.archivar(usuarios.actual(principal), id);
    }

    @PostMapping("/{id}/restaurar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restaurar(@AuthenticationPrincipal OidcUser principal, @PathVariable String id) {
        servicio.restaurar(usuarios.actual(principal), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@AuthenticationPrincipal OidcUser principal, @PathVariable String id) {
        servicio.eliminar(usuarios.actual(principal), id);
    }

    @PostMapping("/flujo")
    public ResponseEntity<StreamingResponseBody> crearEnFlujo(@AuthenticationPrincipal OidcUser principal,
            @RequestBody SolicitudMensaje solicitud, HttpServletResponse respuesta) {
        return flujo(servicio.prepararCrear(usuarios.actual(principal), solicitud.texto()), respuesta);
    }

    @PostMapping("/{id}/mensajes/flujo")
    public ResponseEntity<StreamingResponseBody> enviarEnFlujo(@AuthenticationPrincipal OidcUser principal,
            @PathVariable String id, @RequestBody SolicitudMensaje solicitud, HttpServletResponse respuesta) {
        return flujo(servicio.prepararEnviar(usuarios.actual(principal), id, solicitud.texto()), respuesta);
    }

    @PostMapping("/{id}/responder/flujo")
    public ResponseEntity<StreamingResponseBody> responderEnFlujo(@AuthenticationPrincipal OidcUser principal,
            @PathVariable String id, HttpServletResponse respuesta) {
        return flujo(servicio.prepararResponder(usuarios.actual(principal), id), respuesta);
    }

    @PostMapping("/{id}/documentos/flujo")
    public ResponseEntity<StreamingResponseBody> documentoEnFlujo(@AuthenticationPrincipal OidcUser principal,
            @PathVariable String id, @RequestBody SolicitudDocumento solicitud, HttpServletResponse respuesta) {
        return flujo(servicio.prepararDocumento(usuarios.actual(principal), id, solicitud.tipo(), solicitud.indicaciones()), respuesta);
    }

    private ResponseEntity<StreamingResponseBody> flujo(ServicioConversaciones.Admitida admitida, HttpServletResponse respuesta) {
        StreamingResponseBody cuerpo = salida -> servicio.generarEnFlujo(admitida, new EmisorSse(salida, respuesta));
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "event-stream", StandardCharsets.UTF_8))
                .header("Cache-Control", "no-cache, no-transform")
                .header("X-Accel-Buffering", "no")
                .body(cuerpo);
    }

    /** Escribe eventos SSE (una línea de JSON por evento); si no se puede escribir, la persona ya no está. */
    private static final class EmisorSse implements ServicioConversaciones.Emisor {
        private final OutputStream salida;
        private final HttpServletResponse respuesta;

        EmisorSse(OutputStream salida, HttpServletResponse respuesta) {
            this.salida = salida;
            this.respuesta = respuesta;
        }

        @Override
        public void inicio(UUID idConversacion, String titulo) {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("idConversacion", idConversacion);
            datos.put("titulo", titulo);
            enviar("inicio", datos);
        }

        @Override
        public void fragmento(String texto) {
            enviar("fragmento", Map.of("t", texto));
        }

        @Override
        public void fin(MensajeVista mensaje, String motivo, OcupacionContexto ocupacion) {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("mensaje", mensaje);
            datos.put("interrumpida", mensaje.interrumpida());
            datos.put("motivo", motivo);
            datos.put("contexto", ocupacion);
            enviar("fin", datos);
        }

        @Override
        public void error(ExcepcionApi error) {
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("codigo", error.codigo());
            datos.put("mensaje", error.getMessage());
            datos.put("idConversacion", error.idConversacion());
            try {
                enviar("error", datos);
            } catch (Cancelacion e) {
              // la persona ya no escucha: la respuesta se guarda igualmente
            }
        }

        private void enviar(String evento, Object datos) {
            try {
                salida.write(("event: " + evento + "\ndata: " + JSON.writeValueAsString(datos) + "\n\n").getBytes(StandardCharsets.UTF_8));
                salida.flush();
                respuesta.flushBuffer(); // empuja el evento al navegador sin esperar a que termine la respuesta
            } catch (IOException e) {
                throw new Cancelacion();
            }
        }
    }
}
