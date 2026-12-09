package com.tizaia.cuentas;

import com.tizaia.cuentas.Perfiles.Perfil;
import com.tizaia.cuentas.Perfiles.SolicitudPerfil;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ControladorCuentas {
    private final ServicioUsuarios servicio;

    public ControladorCuentas(ServicioUsuarios servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/yo")
    public Perfil perfil(@AuthenticationPrincipal OidcUser principal) {
        return servicio.perfil(principal);
    }

    @PutMapping("/yo")
    public Perfil actualizar(@AuthenticationPrincipal OidcUser principal, @RequestBody SolicitudPerfil solicitud) {
        return servicio.actualizarPerfil(principal, solicitud.nombre(), solicitud.institucion());
    }
}
