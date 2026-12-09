package com.tizaia.web;

import com.tizaia.cuentas.ServicioUsuarios;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guía de uso (manual interactivo). Las páginas se generan con documentacion/herramientas/generar_manual.py;
 * la parte de administración solo se entrega a las cuentas administradoras (rol leído de la base).
 */
@RestController
public class ControladorGuia {
    private final ServicioUsuarios usuarios;

    public ControladorGuia(ServicioUsuarios usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping("/guia")
    public ResponseEntity<Resource> guia(@AuthenticationPrincipal OidcUser principal) {
        String rol = usuarios.actual(principal).esAdministrador() ? "administrador" : "usuario";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .body(new ClassPathResource("guia/" + rol + ".html"));
    }
}
