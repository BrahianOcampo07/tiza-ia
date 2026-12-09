package com.tizaia.administracion;

import com.tizaia.administracion.ContratosTokens.DetalleTokens;
import com.tizaia.administracion.ContratosTokens.MovimientoAdmin;
import com.tizaia.administracion.ContratosTokens.ResumenTokens;
import com.tizaia.administracion.ContratosTokens.SolicitudAsignacionTokens;
import com.tizaia.administracion.ContratosTokens.UsoUsuario;
import com.tizaia.auditoria.AccionAuditoria;
import com.tizaia.auditoria.ServicioAuditoria;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.cuentas.Usuario;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/tokens")
public class ControladorTokensAdmin {
    private final ServicioUsuarios cuentas;
    private final ServicioTokensAdmin servicio;
    private final ServicioAuditoria auditoria;

    public ControladorTokensAdmin(ServicioUsuarios cuentas, ServicioTokensAdmin servicio, ServicioAuditoria auditoria) {
        this.cuentas = cuentas;
        this.servicio = servicio;
        this.auditoria = auditoria;
    }

    private Usuario admin(OidcUser principal) {
        return cuentas.administrador(principal);
    }

    @GetMapping("/resumen")
    public ResumenTokens resumen(@AuthenticationPrincipal OidcUser principal) {
        admin(principal);
        return servicio.resumen();
    }

    @GetMapping("/usuarios")
    public List<UsoUsuario> usuarios(@AuthenticationPrincipal OidcUser principal, @RequestParam(required = false) String q) {
        admin(principal);
        return servicio.usuarios(q);
    }

    @GetMapping("/usuarios/{id}")
    public DetalleTokens detalle(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id) {
        admin(principal);
        return servicio.detalle(id);
    }

    @PostMapping("/usuarios/{id}/asignar")
    @ResponseStatus(HttpStatus.CREATED)
    public MovimientoAdmin asignar(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id,
            @RequestBody SolicitudAsignacionTokens solicitud) {
        Usuario actor = admin(principal);
        MovimientoAdmin r = servicio.asignar(actor.id(), id, solicitud.tokens(), solicitud.nota());
        auditoria.registrar(actor.id(), actor.correo(), AccionAuditoria.TOKENS_ASIGNADOS, id.toString(), r.usuario(),
                solicitud.tokens() + " tokens");
        return r;
    }

    @GetMapping("/movimientos")
    public List<MovimientoAdmin> movimientos(@AuthenticationPrincipal OidcUser principal) {
        admin(principal);
        return servicio.movimientos();
    }
}
