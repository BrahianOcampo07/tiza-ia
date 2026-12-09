package com.tizaia.suscripciones;

import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.suscripciones.Contratos.MiSuscripcion;
import com.tizaia.suscripciones.Contratos.SolicitudCambioDePlan;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Suscripción del usuario autenticado. El usuario sale siempre de la sesión: no existe ninguna ruta para
 * ver ni cambiar la suscripción de otra persona, y el usuario solo puede SOLICITAR un plan (queda pendiente
 * hasta que un administrador lo active), nunca activarlo por su cuenta.
 */
@RestController
@RequestMapping("/api/suscripcion")
public class ControladorSuscripcion {
    private final ServicioSuscripciones servicio;
    private final ServicioUsuarios usuarios;

    public ControladorSuscripcion(ServicioSuscripciones servicio, ServicioUsuarios usuarios) {
        this.servicio = servicio;
        this.usuarios = usuarios;
    }

    @GetMapping
    public MiSuscripcion ver(@AuthenticationPrincipal OidcUser principal) {
        return servicio.deUsuario(usuarios.actual(principal));
    }

    @PostMapping("/solicitud")
    @ResponseStatus(HttpStatus.CREATED)
    public MiSuscripcion solicitar(@AuthenticationPrincipal OidcUser principal, @RequestBody SolicitudCambioDePlan solicitud) {
        return servicio.solicitarPlan(usuarios.actual(principal), solicitud.planId());
    }

    @DeleteMapping("/solicitud")
    public MiSuscripcion cancelarSolicitud(@AuthenticationPrincipal OidcUser principal) {
        return servicio.cancelarSolicitud(usuarios.actual(principal));
    }
}
