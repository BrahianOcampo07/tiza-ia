package com.tizaia.administracion;

import com.tizaia.administracion.Contratos.DetalleUsuarioAdmin;
import com.tizaia.administracion.Contratos.Indicadores;
import com.tizaia.administracion.Contratos.PlanConUsuarios;
import com.tizaia.administracion.Contratos.SolicitudEdicion;
import com.tizaia.administracion.Contratos.UsuarioAdmin;
import com.tizaia.api.ExcepcionApi;
import com.tizaia.api.Ordenacion;
import com.tizaia.api.Pagina;
import com.tizaia.api.Validaciones;
import com.tizaia.conversaciones.ServicioConsumo;
import com.tizaia.cuentas.EstadoCuenta;
import com.tizaia.cuentas.Institucion;
import com.tizaia.cuentas.RepositorioInstituciones;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.Contratos.PlanVista;
import com.tizaia.suscripciones.Contratos.SuscripcionVista;
import com.tizaia.suscripciones.ServicioPlanes;
import com.tizaia.suscripciones.ServicioSuscripciones;
import com.tizaia.suscripciones.Suscripcion;
import com.tizaia.tokens.ServicioTokens;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicioAdministracion {
    private final RepositorioUsuarios usuarios;
    private final RepositorioInstituciones instituciones;
    private final ServicioSuscripciones suscripciones;
    private final ServicioPlanes planes;
    private final ServicioConsumo consumo;
    private final ServicioTokens tokens;

    public ServicioAdministracion(RepositorioUsuarios usuarios, RepositorioInstituciones instituciones,
                                  ServicioSuscripciones suscripciones, ServicioPlanes planes, ServicioConsumo consumo,
                                  ServicioTokens tokens) {
        this.usuarios = usuarios;
        this.instituciones = instituciones;
        this.suscripciones = suscripciones;
        this.planes = planes;
        this.consumo = consumo;
        this.tokens = tokens;
    }

    /** Columnas ordenables de la tabla de usuarios (lista blanca). */
    static final Map<String, Comparator<UsuarioAdmin>> COLUMNAS_USUARIOS = Map.of(
            "nombre", Ordenacion.texto(UsuarioAdmin::nombre),
            "correo", Ordenacion.texto(UsuarioAdmin::correo),
            "rol", Ordenacion.por(u -> u.rol().name()),
            "estado", Ordenacion.por(u -> u.estado().name()),
            "plan", Ordenacion.texto(UsuarioAdmin::plan),
            "creado", Ordenacion.por(UsuarioAdmin::creado));

    /** Columnas ordenables de la tabla de suscripciones (lista blanca). */
    static final Map<String, Comparator<SuscripcionVista>> COLUMNAS_SUSCRIPCIONES = Map.of(
            "usuario", Ordenacion.texto(SuscripcionVista::usuario),
            "plan", Ordenacion.texto(SuscripcionVista::plan),
            "estado", Ordenacion.por(SuscripcionVista::estado),
            "inicio", Ordenacion.por(SuscripcionVista::inicio),
            "vencimiento", Ordenacion.por(SuscripcionVista::vencimiento),
            "periodicidad", Ordenacion.por(s -> s.periodicidad().name()),
            "precio", Ordenacion.por(SuscripcionVista::precio));

    /** Usuarios filtrados, ordenados y paginados en el servidor. */
    public Pagina<UsuarioAdmin> listarPagina(String texto, String estado, Long planId, String orden, String direccion,
                                             Integer pagina, Integer tamano) {
        String columna = Ordenacion.columna(COLUMNAS_USUARIOS, "creado", orden);
        String sentido = Ordenacion.direccion(direccion, "asc");
        List<UsuarioAdmin> ordenados = Ordenacion.ordenar(listar(texto, estado, planId), COLUMNAS_USUARIOS, columna, sentido);
        return Pagina.de(ordenados, pagina, tamano, columna, sentido);
    }

    /** Suscripciones filtradas, ordenadas y paginadas en el servidor. */
    public Pagina<SuscripcionVista> suscripcionesPagina(String texto, String estado, Long planId, String orden, String direccion,
                                                        Integer pagina, Integer tamano) {
        String columna = Ordenacion.columna(COLUMNAS_SUSCRIPCIONES, "inicio", orden);
        String sentido = Ordenacion.direccion(direccion, "desc");
        List<SuscripcionVista> ordenadas = Ordenacion.ordenar(suscripciones.listar(texto, estado, planId), COLUMNAS_SUSCRIPCIONES, columna, sentido);
        return Pagina.de(ordenadas, pagina, tamano, columna, sentido);
    }

    /** Usuarios con búsqueda (nombre o correo), estado de cuenta y plan activo. Filtra en memoria: escala académica. */
    public List<UsuarioAdmin> listar(String texto, String estado, Long planId) {
        EstadoCuenta estadoCuenta = estadoONulo(estado);
        List<Usuario> todos = usuarios.findAllByOrderByCreadoAsc();
        Map<UUID, Suscripcion> activas = suscripciones.activasDe(todos.stream().map(Usuario::id).toList());
        Instant ahora = Instant.now();
        String buscado = normalizar(texto);
        return todos.stream()
                .filter(u -> estadoCuenta == null || u.estado() == estadoCuenta)
                .filter(u -> planId == null || (activas.get(u.id()) != null && activas.get(u.id()).plan().id().equals(planId)))
                .filter(u -> buscado.isEmpty() || normalizar(u.nombre() + " " + u.correo()).contains(buscado))
                .map(u -> fila(u, activas.get(u.id()), ahora))
                .toList();
    }

    public DetalleUsuarioAdmin detalle(UUID id) {
        Usuario u = usuarios.findDetalladoById(id).orElseThrow(ServicioAdministracion::noEncontrado);
        Suscripcion s = suscripciones.activaDe(id).orElse(null);
        Instant ahora = Instant.now();
        return new DetalleUsuarioAdmin(fila(u, s, ahora), s == null ? null : s.id(), s == null ? null : s.inicio(),
                s == null ? null : s.vencimiento(), s == null ? 0 : suscripciones.consultasDelCiclo(s),
                s == null ? null : s.plan().limiteConsultas());
    }

    public Indicadores indicadores() {
        Instant ahora = Instant.now();
        List<Suscripcion> activas = suscripciones.activas();
        long vencidas = activas.stream().filter(s -> s.estaVencida(ahora)).count();
        List<PlanConUsuarios> porPlan = new ArrayList<>();
        for (PlanVista plan : planes.listar()) {
            porPlan.add(new PlanConUsuarios(plan.nombre(), plan.usuarios()));
        }
        long total = usuarios.count();
        long sinPlan = total - activas.size();
        if (sinPlan > 0) {
            porPlan.add(new PlanConUsuarios("Sin plan activo", sinPlan));
        }
        List<UsuarioAdmin> recientes = usuarios.findTop5ByOrderByCreadoDesc().stream()
                .map(u -> fila(u, null, ahora)).toList();
        return new Indicadores(total, usuarios.countByEstado(EstadoCuenta.ACTIVA), usuarios.countByEstado(EstadoCuenta.SUSPENDIDA),
                activas.size() - vencidas, vencidas, suscripciones.solicitudesPendientes(), porPlan, recientes);
    }

    @Transactional
    public UsuarioAdmin editar(UUID id, SolicitudEdicion solicitud) {
        Usuario u = usuarios.findWithLockById(id).orElseThrow(ServicioAdministracion::noEncontrado);
        String nombre = Validaciones.nombre(solicitud.nombre());
        String nombreInstitucion = Validaciones.institucion(solicitud.institucion());
        Institucion institucion = instituciones.findByNombreIgnoreCase(nombreInstitucion)
                .orElseGet(() -> instituciones.save(new Institucion(nombreInstitucion)));
        u.actualizarPerfil(nombre, institucion);
        return resumen(usuarios.save(u));
    }

    @Transactional
    public UsuarioAdmin suspender(UUID idAdmin, UUID id) {
        Usuario u = protegido(idAdmin, id, "suspender");
        u.suspender();
        return resumen(usuarios.save(u));
    }

    @Transactional
    public UsuarioAdmin reactivar(UUID id) {
        Usuario u = usuarios.findWithLockById(id).orElseThrow(ServicioAdministracion::noEncontrado);
        u.reactivar();
        return resumen(usuarios.save(u));
    }

    @Transactional
    public void eliminar(UUID idAdmin, UUID id) {
        Usuario u = protegido(idAdmin, id, "eliminar");
        consumo.borrarTodoDe(u.id());
        tokens.borrarDe(u.id());
        suscripciones.eliminarDe(u.id());
        usuarios.delete(u);
    }

    private Usuario protegido(UUID idAdmin, UUID id, String accion) {
        if (idAdmin.equals(id)) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "AUTOPROTECCION", "No puedes " + accion + " tu propia cuenta.");
        }
        Usuario u = usuarios.findWithLockById(id).orElseThrow(ServicioAdministracion::noEncontrado);
        if (u.rol() == Rol.ADMIN) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "ADMIN_PROTEGIDO",
                    "Las cuentas de administrador no se pueden " + accion + " desde la plataforma.");
        }
        return u;
    }

    private UsuarioAdmin resumen(Usuario u) {
        return fila(usuarios.findDetalladoById(u.id()).orElse(u), suscripciones.activaDe(u.id()).orElse(null), Instant.now());
    }

    private static UsuarioAdmin fila(Usuario u, Suscripcion activa, Instant ahora) {
        return new UsuarioAdmin(u.id(), u.nombre(), u.correo(), u.institucion(), u.rol(), u.estado(),
                activa == null ? null : activa.plan().nombre(), activa == null ? null : activa.estadoVisible(ahora), u.creado());
    }

    private static EstadoCuenta estadoONulo(String estado) {
        if (estado == null || estado.isBlank()) {
            return null;
        }
        try {
            return EstadoCuenta.valueOf(estado.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw Validaciones.invalido("ESTADO_INVALIDO", "El estado debe ser ACTIVA o SUSPENDIDA.");
        }
    }

    private static ExcepcionApi noEncontrado() {
        return new ExcepcionApi(HttpStatus.NOT_FOUND, "USUARIO_NO_ENCONTRADO", "No encontramos ese usuario.");
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
