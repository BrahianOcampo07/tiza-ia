package com.tizaia.cuentas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

@SpringBootTest(properties = {"tiza.admin.correos=", "spring.datasource.url=" + com.tizaia.PruebaIntegracion.BD_EN_MEMORIA})
class RolesDeAuth0Tests {
    private static final String CLAIM = "https://tiza.ia/roles";

    @Autowired
    private ServicioUsuarios servicio;

    private static DefaultOidcUser principal(String sub, boolean verificado, List<String> roles) {
        OidcIdToken.Builder token = OidcIdToken.withTokenValue("token-de-prueba").subject(sub)
                .claim("email", sub.replace('|', '-') + "@ejemplo.invalid").claim("email_verified", verificado)
                .claim("name", "Persona").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        if (roles != null) {
            token.claim(CLAIM, roles);
        }
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token.build());
    }

    @Test
    @DisplayName("Con el rol «administrador» en el token y correo verificado, la cuenta nueva es ADMIN")
    void adminDesdeAuth0() {
        assertThat(servicio.actual(principal("auth0|r-1", true, List.of("administrador"))).rol()).isEqualTo(Rol.ADMIN);
    }

    @Test
    @DisplayName("Sin el rol de administrador en el token, la cuenta es USUARIO")
    void usuarioDesdeAuth0() {
        assertThat(servicio.actual(principal("auth0|r-2", true, List.of("usuario"))).rol()).isEqualTo(Rol.USUARIO);
        assertThat(servicio.actual(principal("auth0|r-3", true, List.of())).rol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    @DisplayName("El rol de administrador con el correo sin verificar no concede ADMIN")
    void adminSinCorreoVerificado() {
        assertThat(servicio.actual(principal("auth0|r-4", false, List.of("administrador"))).rol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    @DisplayName("Un rol con otro nombre (o con otra capitalización) no concede ADMIN")
    void nombreExacto() {
        assertThat(servicio.actual(principal("auth0|r-5", true, List.of("Administrador", "admin"))).rol()).isEqualTo(Rol.USUARIO);
    }

    @Test
    @DisplayName("Asignar el rol en Auth0 asciende una cuenta existente al siguiente inicio de sesión")
    void ascenso() {
        servicio.actual(principal("auth0|r-6", true, List.of()));
        assertThat(servicio.actual(principal("auth0|r-6", true, List.of("administrador"))).rol()).isEqualTo(Rol.ADMIN);
    }

    @Test
    @DisplayName("Quitar el rol en Auth0 revoca el ADMIN al siguiente inicio de sesión")
    void revocacion() {
        assertThat(servicio.actual(principal("auth0|r-7", true, List.of("administrador"))).rol()).isEqualTo(Rol.ADMIN);
        assertThat(servicio.actual(principal("auth0|r-7", true, List.of())).rol()).isEqualTo(Rol.USUARIO);
        assertThat(servicio.actual(principal("auth0|r-7", true, List.of())).esAdministrador()).isFalse();
    }

    @Test
    @DisplayName("Sin el claim en el token (Action no configurada) el rol local no cambia")
    void sinClaimNoCambia() {
        servicio.actual(principal("auth0|r-8", true, List.of("administrador")));
        assertThat(servicio.actual(principal("auth0|r-8", true, null)).rol()).isEqualTo(Rol.ADMIN);
        assertThat(servicio.actual(principal("auth0|r-9", true, null)).rol()).isEqualTo(Rol.USUARIO);
    }
}
