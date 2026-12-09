package com.tizaia.e2e;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.stereotype.Controller;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

@TestConfiguration
public class ConfiguracionE2E {
    @Bean
    @Order(1)
    SecurityFilterChain cadenaE2E(HttpSecurity http) throws Exception {
        http.securityMatcher("/__e2e/**")
                .authorizeHttpRequests(reglas -> reglas.anyRequest().permitAll())
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    @TestComponent
    @Controller
    @RequestMapping("/__e2e")
    public static class ControladorSesionE2E {
        @GetMapping("/sesion")
        @ResponseBody
        public String iniciarSesion(@RequestParam String sub, @RequestParam(defaultValue = "/app") String destino,
                HttpServletRequest peticion, HttpServletResponse respuesta) throws java.io.IOException {
            Instant ahora = Instant.now();
            OidcIdToken token = OidcIdToken.withTokenValue("token-e2e").subject(sub)
                    .claim("name", "Persona " + sub.substring(sub.length() - 5))
                    .claim("email", sub.substring(sub.length() - 5) + "@ejemplo.invalid").claim("email_verified", true)
                    .issuedAt(ahora).expiresAt(ahora.plusSeconds(3600)).build();
            OidcUser usuario = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), token);
            Authentication autenticacion = new OAuth2AuthenticationToken(usuario, usuario.getAuthorities(), "auth0");
            SecurityContext contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(autenticacion);
            new HttpSessionSecurityContextRepository().saveContext(contexto, peticion, respuesta);
            respuesta.sendRedirect(destino);
            return null;
        }

        @GetMapping("/caducar")
        @ResponseBody
        public String caducar(HttpServletRequest peticion) {
            HttpSession sesion = peticion.getSession(false);
            if (sesion != null) {
                sesion.invalidate();
            }
            return "sesion caducada";
        }
    }
}
