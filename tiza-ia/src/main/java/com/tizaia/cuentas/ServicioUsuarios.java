package com.tizaia.cuentas;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.api.Validaciones;
import com.tizaia.auditoria.ServicioAuditoria;
import com.tizaia.cuentas.Perfiles.Perfil;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.util.Collection;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicioUsuarios {
    static final int NOMBRE_MAXIMO = 100;
    static final int CORREO_MAXIMO = 254;

    private final RepositorioUsuarios repositorio;
    private final RepositorioInstituciones instituciones;
    private final PropiedadesCuentas propiedades;
    private final ServicioSuscripciones suscripciones;
    private final ServicioAuditoria auditoria;

    public ServicioUsuarios(RepositorioUsuarios repositorio, RepositorioInstituciones instituciones,
                            PropiedadesCuentas propiedades, ServicioSuscripciones suscripciones, ServicioAuditoria auditoria) {
        this.repositorio = repositorio;
        this.instituciones = instituciones;
        this.propiedades = propiedades;
        this.suscripciones = suscripciones;
        this.auditoria = auditoria;
    }

    public Usuario actual(OidcUser principal) {
        String sub = principal.getSubject();
        Usuario usuario = repositorio.findBySub(sub).orElseGet(() -> crear(principal, sub));
        sincronizarRol(usuario, principal);
        suscripciones.asegurarPlanInicial(usuario.id());
        return usuario;
    }

    private Optional<Rol> rolDeAuth0(OidcUser principal) {
        Object claim = principal.getClaims().get(propiedades.claimRoles());
        if (!(claim instanceof Collection<?> roles)) {
            return Optional.empty();
        }
        boolean verificado = Boolean.TRUE.equals(principal.getEmailVerified());
        boolean admin = verificado && roles.stream().anyMatch(r -> propiedades.rolAdministrador().equals(r));
        return Optional.of(admin ? Rol.ADMIN : Rol.USUARIO);
    }

    private void sincronizarRol(Usuario usuario, OidcUser principal) {
        rolDeAuth0(principal).filter(rol -> rol != usuario.rol()).ifPresent(rol -> {
            usuario.asignarRol(rol);
            repositorio.save(usuario);
        });
    }

    public Usuario administrador(OidcUser principal) {
        Usuario usuario = actual(principal);
        if (!usuario.esAdministrador() || !usuario.estaActiva()) {
            auditoria.registrarDenegado(usuario.id(), usuario.correo(), "Intento de usar la administración sin permiso");
            throw new ExcepcionApi(HttpStatus.FORBIDDEN, "SIN_PERMISO", "No tienes permiso para esta acción.");
        }
        return usuario;
    }

    private Usuario crear(OidcUser principal, String sub) {
        String correo = limitar(principal.getEmail(), CORREO_MAXIMO);
        boolean verificado = Boolean.TRUE.equals(principal.getEmailVerified());
        Rol rol = rolDeAuth0(principal)
                .orElse(verificado && propiedades.esAdministrador(correo) ? Rol.ADMIN : Rol.USUARIO);
        String nombre = primerNoVacio(principal.getFullName(), correo, "Usuario");
        try {
            return repositorio.saveAndFlush(new Usuario(sub, limitar(nombre, NOMBRE_MAXIMO), correo, rol));
        } catch (DataIntegrityViolationException e) {
            // Dos primeras peticiones simultáneas: gana la que insertó primero.
            return repositorio.findBySub(sub).orElseThrow(() -> e);
        }
    }

    @Transactional
    public Perfil actualizarPerfil(OidcUser principal, String nombre, String institucion) {
        Usuario usuario = actual(principal);
        String nombreLimpio = Validaciones.nombre(nombre);
        String institucionLimpia = Validaciones.institucion(institucion);
        Institucion entidad = instituciones.findByNombreIgnoreCase(institucionLimpia)
                .orElseGet(() -> instituciones.save(new Institucion(institucionLimpia)));
        usuario.actualizarPerfil(nombreLimpio, entidad);
        return Perfil.de(repositorio.save(usuario));
    }

    public Perfil perfil(OidcUser principal) {
        return Perfil.de(actual(principal));
    }

    private static String limitar(String texto, int maximo) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    private static String primerNoVacio(String... opciones) {
        for (String o : opciones) {
            if (o != null && !o.isBlank()) {
                return o;
            }
        }
        return "Usuario";
    }
}
