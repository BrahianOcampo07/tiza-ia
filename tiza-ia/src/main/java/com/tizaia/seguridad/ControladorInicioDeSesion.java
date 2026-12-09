package com.tizaia.seguridad;

import com.tizaia.api.Validaciones;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pantalla de acceso ({@code /login}, RF-07) y, de forma TRANSITORIA hasta integrar Auth0 (D2), un inicio de
 * sesión de pruebas. Este último solo funciona si se activa expresamente ({@code TIZA_AUTH0_LOGIN_DE_PRUEBAS=true})
 * Y Auth0 NO está configurado: en cuanto se definen las credenciales de Auth0 deja de responder y la pantalla
 * pasa a enviar a Auth0, que es quien recibe las credenciales. En el modo de pruebas se acepta cualquier correo
 * y no se valida la contraseña; se crea una sesión de servidor real (cookie, CSRF y rol leído de la base).
 */
@Controller
public class ControladorInicioDeSesion {
    private final PropiedadesAuth0 auth0;

    public ControladorInicioDeSesion(PropiedadesAuth0 auth0) {
        this.auth0 = auth0;
    }

    static boolean activo(PropiedadesAuth0 auth0) {
        return auth0.loginDePruebas() && !auth0.configurado();
    }

    @GetMapping("/login")
    public String pagina(@RequestParam(defaultValue = "false") boolean registro, Model modelo) {
        modelo.addAttribute("registro", registro);
        modelo.addAttribute("modoPruebas", activo(auth0));
        return "login";
    }

    @PostMapping("/login-pruebas")
    public void iniciar(@RequestParam(defaultValue = "") String correo, @RequestParam(defaultValue = "") String nombre,
            @RequestParam(defaultValue = "") String contrasena, @RequestParam(defaultValue = "false") boolean registro,
            HttpServletRequest peticion, HttpServletResponse respuesta)
            throws IOException {
        if (!activo(auth0)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String correoNormalizado = Validaciones.correoONulo(correo);
        boolean contrasenaValida = !contrasena.isEmpty() && contrasena.length() <= 128
                && (!registro || contrasena.length() >= 8);
        if (correoNormalizado == null || !contrasenaValida || !Validaciones.nombreOpcionalValido(nombre)) {
            respuesta.sendRedirect(registro ? "/login?error&registro=true" : "/login?error");
            return;
        }
        String nombreVisible = nombre.isBlank() ? correoNormalizado.substring(0, correoNormalizado.indexOf('@'))
                : Validaciones.limpiar(nombre);
        Instant ahora = Instant.now();
        OidcIdToken token = OidcIdToken.withTokenValue("token-de-pruebas").subject("pruebas|" + correoNormalizado)
                .claim("name", nombreVisible).claim("email", correoNormalizado).claim("email_verified", true)
                .issuedAt(ahora).expiresAt(ahora.plusSeconds(8 * 3600)).build();
        OidcUser usuario = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
        Authentication autenticacion = new OAuth2AuthenticationToken(usuario, usuario.getAuthorities(), "auth0");
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacion);
        new HttpSessionSecurityContextRepository().saveContext(contexto, peticion, respuesta);
        respuesta.sendRedirect("/app");
    }
}
