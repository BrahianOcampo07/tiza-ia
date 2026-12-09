package com.tizaia.administracion;

import com.tizaia.administracion.Contratos.DetalleUsuarioAdmin;
import com.tizaia.administracion.Contratos.Indicadores;
import com.tizaia.administracion.Contratos.SolicitudEdicion;
import com.tizaia.administracion.Contratos.UsuarioAdmin;
import com.tizaia.auditoria.AccionAuditoria;
import com.tizaia.auditoria.ServicioAuditoria;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.Contratos.PlanVista;
import com.tizaia.suscripciones.Contratos.SolicitudActivo;
import com.tizaia.suscripciones.Contratos.SolicitudAsignacion;
import com.tizaia.suscripciones.Contratos.SolicitudPlan;
import com.tizaia.suscripciones.Contratos.SuscripcionVista;
import com.tizaia.suscripciones.ServicioPlanes;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API de administración del SaaS. CADA método comprueba primero el rol ADMIN contra la base de datos
 * ({@link ServicioUsuarios#administrador}); el rol nunca se toma de la sesión ni del cliente.
 */
@RestController
@RequestMapping("/api/admin")
public class ControladorAdministracion {
    private final ServicioUsuarios cuentas;
    private final ServicioAdministracion administracion;
    private final ServicioPlanes planes;
    private final ServicioSuscripciones suscripciones;
    private final ServicioAuditoria auditoria;

    public ControladorAdministracion(ServicioUsuarios cuentas, ServicioAdministracion administracion,
                                     ServicioPlanes planes, ServicioSuscripciones suscripciones, ServicioAuditoria auditoria) {
        this.cuentas = cuentas;
        this.administracion = administracion;
        this.planes = planes;
        this.suscripciones = suscripciones;
        this.auditoria = auditoria;
    }

    private Usuario admin(OidcUser principal) {
        return cuentas.administrador(principal);
    }

    private void auditar(Usuario actor, AccionAuditoria accion, Object objetivoId, String objetivo, String detalle) {
        auditoria.registrar(actor.id(), actor.correo(), accion, objetivoId == null ? null : objetivoId.toString(), objetivo, detalle);
    }

    @GetMapping("/indicadores")
    public Indicadores indicadores(@AuthenticationPrincipal OidcUser principal) {
        admin(principal);
        return administracion.indicadores();
    }

    @GetMapping("/usuarios")
    public List<UsuarioAdmin> usuarios(@AuthenticationPrincipal OidcUser principal,
            @RequestParam(required = false) String q, @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long planId) {
        admin(principal);
        return administracion.listar(q, estado, planId);
    }

    @GetMapping("/usuarios/{id}")
    public DetalleUsuarioAdmin detalle(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        admin(principal);
        return administracion.detalle(id);
    }

    @PutMapping("/usuarios/{id}")
    public UsuarioAdmin editar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id,
            @RequestBody SolicitudEdicion solicitud) {
        Usuario actor = admin(principal);
        UsuarioAdmin r = administracion.editar(id, solicitud);
        auditar(actor, AccionAuditoria.USUARIO_EDITADO, id, r.correo(), "Nombre e institución actualizados");
        return r;
    }

    @PostMapping("/usuarios/{id}/suspender")
    public UsuarioAdmin suspender(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        UsuarioAdmin r = administracion.suspender(actor.id(), id);
        auditar(actor, AccionAuditoria.USUARIO_SUSPENDIDO, id, r.correo(), null);
        return r;
    }

    @PostMapping("/usuarios/{id}/reactivar")
    public UsuarioAdmin reactivar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        UsuarioAdmin r = administracion.reactivar(id);
        auditar(actor, AccionAuditoria.USUARIO_REACTIVADO, id, r.correo(), null);
        return r;
    }

    @DeleteMapping("/usuarios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        String correo = administracion.detalle(id).usuario().correo();
        administracion.eliminar(actor.id(), id);
        auditar(actor, AccionAuditoria.USUARIO_ELIMINADO, id, correo, "Cuenta y datos asociados eliminados");
    }

    @GetMapping("/planes")
    public List<PlanVista> planes(@AuthenticationPrincipal OidcUser principal) {
        admin(principal);
        return planes.listar();
    }

    @PostMapping("/planes")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanVista crearPlan(@AuthenticationPrincipal OidcUser principal, @RequestBody SolicitudPlan solicitud) {
        Usuario actor = admin(principal);
        PlanVista r = planes.crear(solicitud);
        auditar(actor, AccionAuditoria.PLAN_CREADO, r.id(), r.nombre(), null);
        return r;
    }

    @PutMapping("/planes/{id}")
    public PlanVista editarPlan(@AuthenticationPrincipal OidcUser principal, @PathVariable long id,
            @RequestBody SolicitudPlan solicitud) {
        Usuario actor = admin(principal);
        PlanVista r = planes.editar(id, solicitud);
        auditar(actor, AccionAuditoria.PLAN_EDITADO, id, r.nombre(), null);
        return r;
    }

    @PutMapping("/planes/{id}/activo")
    public PlanVista activarPlan(@AuthenticationPrincipal OidcUser principal, @PathVariable long id,
            @RequestBody SolicitudActivo solicitud) {
        Usuario actor = admin(principal);
        PlanVista r = planes.fijarActivo(id, solicitud.activo());
        auditar(actor, r.activo() ? AccionAuditoria.PLAN_ACTIVADO : AccionAuditoria.PLAN_DESACTIVADO, id, r.nombre(), null);
        return r;
    }

    @GetMapping("/suscripciones")
    public List<SuscripcionVista> suscripciones(@AuthenticationPrincipal OidcUser principal,
            @RequestParam(required = false) String q, @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long planId) {
        admin(principal);
        return suscripciones.listar(q, estado, planId);
    }

    @PostMapping("/suscripciones")
    @ResponseStatus(HttpStatus.CREATED)
    public SuscripcionVista asignar(@AuthenticationPrincipal OidcUser principal, @RequestBody SolicitudAsignacion solicitud) {
        Usuario actor = admin(principal);
        SuscripcionVista r = suscripciones.asignar(solicitud.usuarioId(), solicitud.planId());
        auditarSuscripcion(actor, AccionAuditoria.SUSCRIPCION_ASIGNADA, r);
        return r;
    }

    @PostMapping("/suscripciones/{id}/activar")
    public SuscripcionVista activar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        SuscripcionVista r = suscripciones.activar(id);
        auditarSuscripcion(actor, AccionAuditoria.SUSCRIPCION_ACTIVADA, r);
        return r;
    }

    @PostMapping("/suscripciones/{id}/renovar")
    public SuscripcionVista renovar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        SuscripcionVista r = suscripciones.renovar(id);
        auditarSuscripcion(actor, AccionAuditoria.SUSCRIPCION_RENOVADA, r);
        return r;
    }

    @PostMapping("/suscripciones/{id}/cancelar")
    public SuscripcionVista cancelar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        Usuario actor = admin(principal);
        SuscripcionVista r = suscripciones.cancelar(id);
        auditarSuscripcion(actor, AccionAuditoria.SUSCRIPCION_CANCELADA, r);
        return r;
    }

    private void auditarSuscripcion(Usuario actor, AccionAuditoria accion, SuscripcionVista s) {
        auditar(actor, accion, s.id(), s.correo(), "Plan: " + s.plan());
    }
}
