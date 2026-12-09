package com.tizaia.web;

import com.tizaia.cuentas.Perfiles.Perfil;
import com.tizaia.cuentas.ServicioUsuarios;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(assignableTypes = {ControladorVistas.class, com.tizaia.administracion.ControladorVistasAdmin.class,
        org.springframework.boot.webmvc.error.ErrorController.class})
public class AtributosGlobales {
    private final ServicioUsuarios usuarios;

    public AtributosGlobales(ServicioUsuarios usuarios) {
        this.usuarios = usuarios;
    }

    @ModelAttribute("usuario")
    public Perfil usuario(@AuthenticationPrincipal OidcUser principal) {
        return principal == null ? null : usuarios.perfil(principal);
    }
}
