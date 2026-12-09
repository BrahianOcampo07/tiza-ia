package com.tizaia.seguridad;

import com.tizaia.api.ErrorApi;
import com.tizaia.cuentas.RepositorioUsuarios;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Cuentas suspendidas: en cada petición a la aplicación se consulta el estado de la cuenta en la base de datos
 * (no en la sesión), de modo que una suspensión surte efecto de inmediato aunque la persona tenga la sesión
 * abierta. Si está suspendida se cierra su sesión; la API responde 403 y las páginas redirigen al acceso con un aviso.
 * No se crea ningún usuario aquí: solo se lee.
 */
public class FiltroCuentaSuspendida extends OncePerRequestFilter {
    private final RepositorioUsuarios usuarios;

    public FiltroCuentaSuspendida(RepositorioUsuarios usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest peticion) {
        String ruta = peticion.getRequestURI();
        return !(ruta.startsWith("/app") || ruta.startsWith("/admin") || ruta.startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null && autenticacion.getPrincipal() instanceof OidcUser oidc
                && usuarios.findBySub(oidc.getSubject()).map(u -> !u.estaActiva()).orElse(false)) {
            var sesion = peticion.getSession(false);
            if (sesion != null) {
                sesion.invalidate();
            }
            SecurityContextHolder.clearContext();
            if (peticion.getRequestURI().startsWith("/api/")) {
                respuesta.setStatus(HttpStatus.FORBIDDEN.value());
                respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
                respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
                respuesta.getWriter().write(ErrorApi.de("CUENTA_SUSPENDIDA",
                        "Tu cuenta está suspendida. Contacta al administrador de Tiza IA.").comoJson());
            } else {
                respuesta.sendRedirect("/login?suspendida");
            }
            return;
        }
        cadena.doFilter(peticion, respuesta);
    }
}
