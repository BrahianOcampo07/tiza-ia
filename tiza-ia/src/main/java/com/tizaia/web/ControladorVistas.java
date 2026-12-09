package com.tizaia.web;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.conversaciones.Contratos.DetalleConversacion;
import com.tizaia.conversaciones.ServicioConversaciones;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.ServicioPlanes;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Controller
public class ControladorVistas {
    /** Consultas de ejemplo para el estado vacío (a validar por un revisor jurídico antes de publicarse). */
    static final List<String> EJEMPLOS = List.of(
            "¿Qué pasos debo seguir antes de aplicar una sanción disciplinaria a un estudiante?",
            "¿Qué debo tener en cuenta al contratar un docente por horas?",
            "¿Cómo debo informar a las familias sobre el uso de sus datos en la matrícula?",
            "¿Cómo debo actuar ante un caso de acoso escolar entre estudiantes?");

    static final List<String> TEMAS = List.of("Debido proceso", "Contratación docente", "Protección de datos", "Convivencia escolar");

    private final ServicioConversaciones conversaciones;
    private final ServicioUsuarios usuarios;
    private final AgrupadorHistorial agrupador;
    private final ServicioPlanes planes;
    private final ServicioSuscripciones suscripciones;
    private final JsonMapper json;

    /** RF-06: antes de usar la aplicación se completa el registro con la institución. */
    @Value("${tiza.registro.exigir-institucion:true}")
    private boolean exigirInstitucion;

    public ControladorVistas(ServicioConversaciones conversaciones, ServicioUsuarios usuarios, AgrupadorHistorial agrupador,
                             ServicioPlanes planes, ServicioSuscripciones suscripciones, JsonMapper json) {
        this.conversaciones = conversaciones;
        this.usuarios = usuarios;
        this.agrupador = agrupador;
        this.planes = planes;
        this.suscripciones = suscripciones;
        this.json = json;
    }

    @GetMapping("/")
    public String inicio() {
        return "inicio";
    }

    @GetMapping("/terminos")
    public String terminos() {
        return "terminos";
    }

    @GetMapping("/privacidad")
    public String privacidad() {
        return "privacidad";
    }

    @GetMapping("/planes")
    public String planes(Model modelo) {
        modelo.addAttribute("planes", planes.activos());
        return "planes";
    }

    /** El perfil y la suscripción viven en la ventana «Plan y ajustes» de la aplicación: estas direcciones solo la abren. */
    @GetMapping("/app/suscripcion")
    public String suscripcion() {
        return "redirect:/app?ajustes=suscripcion";
    }

    @GetMapping("/app/perfil")
    public String perfil() {
        return "redirect:/app?ajustes=cuenta";
    }

    /** Contenido de la pestaña «Suscripción» de la ventana (fragmento HTML que carga ajustes.js). */
    @GetMapping("/app/ajustes/suscripcion")
    public String ajustesSuscripcion(@AuthenticationPrincipal OidcUser principal, Model modelo) {
        Usuario usuario = usuarios.actual(principal);
        if (usuario.esAdministrador()) {
            return "redirect:/admin";
        }
        modelo.addAttribute("mi", suscripciones.deUsuario(usuario));
        return "fragmentos-ajustes :: suscripcion";
    }

    /** Contenido de la pestaña «Cuenta» (formulario de perfil). */
    @GetMapping("/app/ajustes/cuenta")
    public String ajustesCuenta(@AuthenticationPrincipal OidcUser principal) {
        return usuarios.actual(principal).esAdministrador() ? "redirect:/admin" : "fragmentos-ajustes :: cuenta";
    }

    @GetMapping("/app/registro")
    public String registro(@AuthenticationPrincipal OidcUser principal) {
        Usuario usuario = usuarios.actual(principal);
        if (usuario.esAdministrador()) {
            return "redirect:/admin";
        }
        return usuario.perfilCompleto() ? "redirect:/app" : "registro";
    }

    private boolean faltaRegistro(Usuario usuario) {
        return exigirInstitucion && !usuario.perfilCompleto();
    }

    @GetMapping("/app")
    public String nuevaConsulta(@AuthenticationPrincipal OidcUser principal, Model modelo) {
        Usuario usuario = usuarios.actual(principal);
        if (usuario.esAdministrador()) {
            return "redirect:/admin";
        }
        if (faltaRegistro(usuario)) {
            return "redirect:/app/registro";
        }
        cargarHistorial(modelo, usuario);
        modelo.addAttribute("puedeDocumentos", suscripciones.generaDocumentos(usuario.id()));
        modelo.addAttribute("activa", null);
        modelo.addAttribute("mensajes", List.of());
        modelo.addAttribute("ejemplos", EJEMPLOS);
        modelo.addAttribute("temas", TEMAS);
        modelo.addAttribute("limite", ServicioConversaciones.LONGITUD_MAXIMA);
        return "consulta";
    }

    @GetMapping("/app/c/{id}")
    public String conversacion(@AuthenticationPrincipal OidcUser principal, @PathVariable String id, Model modelo) {
        Usuario usuario = usuarios.actual(principal);
        if (usuario.esAdministrador()) {
            return "redirect:/admin";
        }
        if (faltaRegistro(usuario)) {
            return "redirect:/app/registro";
        }
        DetalleConversacion detalle;
        try {
            detalle = conversaciones.detalle(usuario, id);
        } catch (ExcepcionApi e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        cargarHistorial(modelo, usuario);
        modelo.addAttribute("puedeDocumentos", suscripciones.generaDocumentos(usuario.id()));
        modelo.addAttribute("activa", detalle.id());
        modelo.addAttribute("titulo", detalle.titulo());
        modelo.addAttribute("archivada", detalle.archivada());
        modelo.addAttribute("archivadasAbiertas", detalle.archivada());
        modelo.addAttribute("mensajes", detalle.mensajes());
        modelo.addAttribute("contextoJson", json.writeValueAsString(detalle.contexto()));
        modelo.addAttribute("ejemplos", EJEMPLOS);
        modelo.addAttribute("temas", TEMAS);
        modelo.addAttribute("limite", ServicioConversaciones.LONGITUD_MAXIMA);
        return "consulta";
    }

    private void cargarHistorial(Model modelo, Usuario usuario) {
        modelo.addAttribute("grupos", agrupador.agrupar(conversaciones.listar(usuario)));
        modelo.addAttribute("archivadas", conversaciones.listarArchivadas(usuario));
    }
}
