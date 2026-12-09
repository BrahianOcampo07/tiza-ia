package com.tizaia.seguridad;

import com.tizaia.api.ErrorApi;
import com.tizaia.cuentas.PropiedadesCuentas;
import com.tizaia.cuentas.RepositorioUsuarios;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Identidad y sesión (RF-07, RF-09, RNF-02 nivel avanzado, D2 y D7): Auth0 por OpenID Connect con flujo
 * de código en el servidor, sesión en el servidor con cookie {@code HttpOnly} y CSRF en toda petición que
 * modifica datos. Los tokens de Auth0 nunca llegan al navegador.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({PropiedadesAuth0.class, PropiedadesCuentas.class})
public class ConfiguracionSeguridad {
    private static final Logger registro = LoggerFactory.getLogger(ConfiguracionSeguridad.class);
    private static final String DOMINIO_SIN_CONFIGURAR = "auth0-sin-configurar.invalid";

    static final String POLITICA_DE_CONTENIDO = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; "
            + "base-uri 'self'; frame-ancestors 'none'";

    private static final RequestMatcher ES_API = (HttpServletRequest peticion) ->
            peticion.getRequestURI().startsWith("/api/");

    private static final RequestMatcher ES_PAGINA = (HttpServletRequest peticion) -> !ES_API.matches(peticion);

    @Bean
    ClientRegistrationRepository registrosDeClientes(PropiedadesAuth0 auth0) {
        String dominio = auth0.configurado() ? auth0.dominio().strip() : DOMINIO_SIN_CONFIGURAR;
        if (!auth0.configurado()) {
            registro.warn("Auth0 no está configurado: el inicio de sesión no funcionará hasta definir "
                    + "AUTH0_DOMINIO, AUTH0_CLIENT_ID y AUTH0_CLIENT_SECRET.");
        }
        String base = "https://" + dominio;
        ClientRegistration auth0Registro = ClientRegistration.withRegistrationId("auth0")
                .clientId(auth0.configurado() ? auth0.clienteId() : "sin-configurar")
                .clientSecret(auth0.configurado() ? auth0.clienteSecreto() : "sin-configurar")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri(base + "/authorize")
                .tokenUri(base + "/oauth/token")
                .jwkSetUri(base + "/.well-known/jwks.json")
                .userInfoUri(base + "/userinfo")
                .issuerUri(base + "/")
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .clientName("Auth0")
                .build();
        return new InMemoryClientRegistrationRepository(auth0Registro);
    }

    @Bean
    SecurityFilterChain cadenaDeSeguridad(HttpSecurity http, PropiedadesAuth0 auth0, RepositorioUsuarios usuarios) throws Exception {
        http
                // Una cuenta suspendida pierde el acceso de inmediato, aunque tenga una sesión abierta.
                .addFilterAfter(new FiltroCuentaSuspendida(usuarios), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(reglas -> reglas
                        .requestMatchers("/", "/planes", "/terminos", "/privacidad", "/login", "/login-pruebas", "/css/**", "/js/**", "/fuentes/**", "/img/**", "/error", "/error/**").permitAll()
                        .anyRequest().authenticated())
                // Política de contenido: solo recursos propios; sin scripts ni estilos en línea (defensa en profundidad contra XSS).
                .headers(cabeceras -> cabeceras.contentSecurityPolicy(csp -> csp.policyDirectives(POLITICA_DE_CONTENIDO)))
                .oauth2Login(login -> login.loginPage("/login").defaultSuccessUrl("/app", false))
                .logout(salida -> salida.logoutSuccessHandler((peticion, respuesta, autenticacion) ->
                        respuesta.sendRedirect(urlDeCierreDeSesion(auth0))))
                .exceptionHandling(errores -> errores
                        .defaultAuthenticationEntryPointFor(this::responderNoAutenticado, ES_API)
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint(ControladorInicioDeSesion.activo(auth0)
                                        ? "/login" : "/oauth2/authorization/auth0"), ES_PAGINA)
                        .accessDeniedHandler(this::responderAccesoDenegado));
        return http.build();
    }

    private void responderNoAutenticado(HttpServletRequest peticion, HttpServletResponse respuesta,
            AuthenticationException error) throws java.io.IOException {
        escribirError(respuesta, HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Inicia sesión para continuar.");
    }

    private void responderAccesoDenegado(HttpServletRequest peticion, HttpServletResponse respuesta,
            org.springframework.security.access.AccessDeniedException error) throws java.io.IOException {
        if (!ES_API.matches(peticion)) {
            respuesta.sendError(HttpStatus.FORBIDDEN.value());
            return;
        }
        boolean csrf = error instanceof CsrfException;
        escribirError(respuesta, HttpStatus.FORBIDDEN, csrf ? "CSRF_INVALIDO" : "SIN_PERMISO",
                csrf ? "La sesión de la página caducó. Recarga e intenta de nuevo." : "No tienes permiso para esta acción.");
    }

    private static void escribirError(HttpServletResponse respuesta, HttpStatus estado, String codigo, String mensaje)
            throws java.io.IOException {
        respuesta.setStatus(estado.value());
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        respuesta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        respuesta.getWriter().write(ErrorApi.de(codigo, mensaje).comoJson());
    }

    static String urlDeCierreDeSesion(PropiedadesAuth0 auth0) {
        if (!auth0.configurado()) {
            return "/";
        }
        return "https://" + auth0.dominio().strip() + "/v2/logout?client_id="
                + URLEncoder.encode(auth0.clienteId(), StandardCharsets.UTF_8)
                + "&returnTo=" + URLEncoder.encode(auth0.urlRetorno(), StandardCharsets.UTF_8);
    }
}
