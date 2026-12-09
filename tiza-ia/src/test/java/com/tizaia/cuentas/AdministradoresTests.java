package com.tizaia.cuentas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.time.Instant;

@SpringBootTest(properties = {"tiza.admin.correos=jefe@ejemplo.invalid, OTRO@ejemplo.invalid",
        "spring.datasource.url=" + com.tizaia.PruebaIntegracion.BD_EN_MEMORIA})
class AdministradoresTests {
    @Autowired
    private ServicioUsuarios servicio;

    private static DefaultOidcUser principal(String sub, String correo, boolean verificado) {
        OidcIdToken token = OidcIdToken.withTokenValue("token-de-prueba").subject(sub).claim("email", correo)
                .claim("email_verified", verificado).claim("name", "Persona").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).build();
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
    }

    @Test
    @DisplayName("Un correo configurado y verificado recibe el rol ADMIN al crearse la cuenta")
    void correoVerificadoRecibeAdmin() {
        assertThat(servicio.actual(principal("auth0|admin-1", "Jefe@Ejemplo.invalid", true)).rol()).isEqualTo(Rol.ADMIN);
        assertThat(servicio.actual(principal("auth0|admin-2", "otro@ejemplo.invalid", true)).rol()).isEqualTo(Rol.ADMIN);
    }

    @Test
    @DisplayName("Un correo configurado pero NO verificado no recibe ADMIN")
    void correoSinVerificarNoRecibeAdmin() {
        assertThat(servicio.actual(principal("auth0|falso-1", "jefe@ejemplo.invalid", false)).rol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    @DisplayName("Un correo no configurado recibe el rol USUARIO")
    void otroCorreoEsUsuario() {
        assertThat(servicio.actual(principal("auth0|comun-1", "comun@ejemplo.invalid", true)).rol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    @DisplayName("El rol de una cuenta existente no cambia aunque su correo luego coincida")
    void rolNoCambiaDespuesDeCrearse() {
        servicio.actual(principal("auth0|estable-1", "estable@ejemplo.invalid", true));
        assertThat(servicio.actual(principal("auth0|estable-1", "jefe@ejemplo.invalid", true)).rol()).isEqualTo(Rol.USUARIO);
    }
}
