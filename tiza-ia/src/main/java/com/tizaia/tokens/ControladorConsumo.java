package com.tizaia.tokens;

import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.ServicioSuscripciones;
import com.tizaia.tokens.Contratos.ConsumoTokens;
import com.tizaia.tokens.Contratos.MovimientoVista;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Consumo de tokens del usuario autenticado. El usuario sale siempre de la sesión: no existe ninguna ruta para ver
 * el consumo de otra persona. Disponible aunque el cupo esté agotado (el historial nunca se bloquea).
 */
@RestController
@RequestMapping("/api/consumo")
public class ControladorConsumo {
    private static final int HISTORIAL = 50;

    private final ServicioUsuarios usuarios;
    private final ServicioSuscripciones suscripciones;
    private final ServicioTokens tokens;

    public ControladorConsumo(ServicioUsuarios usuarios, ServicioSuscripciones suscripciones, ServicioTokens tokens) {
        this.usuarios = usuarios;
        this.suscripciones = suscripciones;
        this.tokens = tokens;
    }

    @GetMapping
    public ConsumoTokens ver(@AuthenticationPrincipal OidcUser principal) {
        Usuario usuario = usuarios.actual(principal);
        return suscripciones.cupoActual(usuario.id()).map(ConsumoTokens::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sin plan vigente"));
    }

    @GetMapping("/movimientos")
    public List<MovimientoVista> movimientos(@AuthenticationPrincipal OidcUser principal) {
        Usuario usuario = usuarios.actual(principal);
        return tokens.historialDe(usuario.id(), HISTORIAL).stream().map(MovimientoVista::de).toList();
    }
}
