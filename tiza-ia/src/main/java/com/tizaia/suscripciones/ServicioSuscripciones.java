package com.tizaia.suscripciones;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.conversaciones.ServicioConsumo;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.Contratos.MiSuscripcion;
import com.tizaia.suscripciones.Contratos.PlanVista;
import com.tizaia.suscripciones.Contratos.SuscripcionVista;
import com.tizaia.tokens.Contratos.ConsumoTokens;
import com.tizaia.tokens.ServicioTokens;
import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suscripciones (RF-12) y control de funcionalidades según el plan. Toda operación que cambia el plan o
 * consume cupo bloquea primero la fila del usuario: las peticiones simultáneas se ejecutan una tras otra y
 * no pueden superar el límite ni dejar dos suscripciones activas (la base lo impide además con una
 * restricción única). Sin pasarela de pago: el usuario solicita un plan y un administrador lo activa.
 */
@Service
public class ServicioSuscripciones {
    private static final Logger registro = LoggerFactory.getLogger(ServicioSuscripciones.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"))
            .withZone(ZoneId.of("America/Bogota"));

    private final RepositorioSuscripciones suscripciones;
    private final RepositorioUsuarios usuarios;
    private final ServicioPlanes planes;
    private final ServicioConsumo consumo;
    private final ServicioTokens tokens;

    public ServicioSuscripciones(RepositorioSuscripciones suscripciones, RepositorioUsuarios usuarios,
                                 ServicioPlanes planes, ServicioConsumo consumo, ServicioTokens tokens) {
        this.suscripciones = suscripciones;
        this.usuarios = usuarios;
        this.planes = planes;
        this.consumo = consumo;
        this.tokens = tokens;
    }

    public void asegurarPlanInicial(UUID usuarioId) {
        if (suscripciones.existsByUsuarioId(usuarioId)) {
            return;
        }
        try {
            planes.predeterminado().ifPresent(plan ->
                    suscripciones.saveAndFlush(Suscripcion.activa(usuarioId, plan, Instant.now())));
        } catch (DataIntegrityViolationException e) {
            registro.debug("El plan inicial ya fue asignado por otra petición simultánea.");
        }
    }

    @Transactional
    public UUID admitirConsulta(UUID usuarioId) {
        Usuario usuario = usuarios.findWithLockById(usuarioId).orElseThrow(SIN_SESION);
        Instant ahora = Instant.now();
        Optional<Suscripcion> activa = suscripciones.findByUsuarioIdAndEstado(usuarioId, EstadoSuscripcion.ACTIVA);
        Optional<Suscripcion> vigente = activa.filter(s -> !s.estaVencida(ahora));
        long usadas = vigente.map(s -> consumo.consultasDesde(usuarioId, s.inicioDelCiclo(ahora))).orElse(0L);
        ServicioTokens.Cupo cupo = vigente.map(s -> cupoDe(s, ahora)).orElse(null);
        Bloqueo bloqueo = bloqueo(usuario, activa.orElse(null), usadas, cupo, ahora);
        if (bloqueo != null) {
            throw new ExcepcionApi(HttpStatus.FORBIDDEN, bloqueo.codigo(), bloqueo.mensaje());
        }
        return tokens.reservar(usuarioId, cupo.disponible());
    }

    /** Matriz de permisos por plan (RF-08): generar documentos exige un plan vigente que lo incluya. */
    public boolean generaDocumentos(UUID usuarioId) {
        Instant ahora = Instant.now();
        return suscripciones.findByUsuarioIdAndEstado(usuarioId, EstadoSuscripcion.ACTIVA)
                .filter(s -> !s.estaVencida(ahora) && s.plan().generaDocumentos())
                .isPresent();
    }

    public void exigirGeneracionDeDocumentos(UUID usuarioId) {
        if (!generaDocumentos(usuarioId)) {
            throw new ExcepcionApi(HttpStatus.FORBIDDEN, "FUNCION_NO_INCLUIDA",
                    "Tu plan no incluye la generación de documentos. Está disponible en el plan Avanzado.");
        }
    }

    public Optional<ServicioTokens.Cupo> cupoActual(UUID usuarioId) {
        Instant ahora = Instant.now();
        return suscripciones.findByUsuarioIdAndEstado(usuarioId, EstadoSuscripcion.ACTIVA)
                .filter(s -> !s.estaVencida(ahora)).map(s -> cupoDe(s, ahora));
    }

    public ServicioTokens.Cupo cupoDe(Suscripcion s) {
        return cupoDe(s, Instant.now());
    }

    private ServicioTokens.Cupo cupoDe(Suscripcion s, Instant ahora) {
        return tokens.cupo(s.usuarioId(), s.inicioDelCiclo(ahora), s.finDelCiclo(ahora), s.plan().limiteTokens(), ahora);
    }

    private record Bloqueo(String codigo, String mensaje) {
    }

    private static final java.util.function.Supplier<ExcepcionApi> SIN_SESION = () ->
            new ExcepcionApi(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Inicia sesión para continuar.");

    private static Bloqueo bloqueo(Usuario usuario, Suscripcion activa, long usadas, ServicioTokens.Cupo cupo, Instant ahora) {
        if (!usuario.estaActiva()) {
            return new Bloqueo("CUENTA_SUSPENDIDA", "Tu cuenta está suspendida. Contacta al administrador de Tiza IA.");
        }
        if (activa == null) {
            return new Bloqueo("SIN_PLAN", "No tienes un plan activo. Elige un plan en la sección Suscripción.");
        }
        if (activa.estaVencida(ahora)) {
            return new Bloqueo("SUSCRIPCION_VENCIDA", "Tu suscripción venció el " + FECHA.format(activa.vencimiento())
                    + ". Solicita su renovación en la sección Suscripción.");
        }
        int limite = activa.plan().limiteConsultas();
        if (usadas >= limite) {
            return new Bloqueo("LIMITE_ALCANZADO", "Alcanzaste el límite de " + limite + " consultas del plan "
                    + activa.plan().nombre() + ". El cupo se restablece el " + FECHA.format(activa.finDelCiclo(ahora))
                    + "; también puedes cambiar de plan en la sección Suscripción.");
        }
        if (cupo != null && cupo.disponible() <= 0) {
            return new Bloqueo("TOKENS_AGOTADOS", "Agotaste los tokens del plan " + activa.plan().nombre()
                    + ". Se restablecen el " + FECHA.format(cupo.renovacion()) + "; mientras tanto puedes seguir consultando tu historial"
                    + " y cambiar de plan en la sección Suscripción.");
        }
        return null;
    }

    public MiSuscripcion deUsuario(Usuario usuario) {
        asegurarPlanInicial(usuario.id());
        Instant ahora = Instant.now();
        Optional<Suscripcion> activa = suscripciones.findByUsuarioIdAndEstado(usuario.id(), EstadoSuscripcion.ACTIVA);
        Suscripcion s = activa.orElse(null);
        long usadas = s == null ? 0 : consumo.consultasDesde(usuario.id(), s.inicioDelCiclo(ahora));
        long limite = s == null ? 0 : s.plan().limiteConsultas();
        ServicioTokens.Cupo cupo = s == null || s.estaVencida(ahora) ? null : cupoDe(s, ahora);
        Bloqueo bloqueo = bloqueo(usuario, s, usadas, cupo, ahora);
        PlanVista solicitado = suscripciones.findByUsuarioIdAndEstado(usuario.id(), EstadoSuscripcion.PENDIENTE)
                .map(p -> planes.vista(p.plan())).orElse(null);
        return new MiSuscripcion(
                s == null ? null : planes.vista(s.plan()),
                s == null ? null : s.estadoVisible(ahora),
                s == null ? null : s.inicio(),
                s == null ? null : s.vencimiento(),
                usadas,
                Math.max(0, limite - usadas),
                s == null ? null : s.finDelCiclo(ahora),
                bloqueo == null,
                bloqueo == null ? null : bloqueo.mensaje(),
                solicitado,
                planes.activos(),
                cupo == null ? null : ConsumoTokens.de(cupo));
    }

    @Transactional
    public MiSuscripcion solicitarPlan(Usuario solicitante, Long planId) {
        if (planId == null) {
            throw new ExcepcionApi(HttpStatus.BAD_REQUEST, "PLAN_REQUERIDO", "Elige un plan.");
        }
        Usuario usuario = bloquear(solicitante.id());
        if (!usuario.estaActiva()) {
            throw new ExcepcionApi(HttpStatus.FORBIDDEN, "CUENTA_SUSPENDIDA", "Tu cuenta está suspendida. Contacta al administrador de Tiza IA.");
        }
        Plan plan = exigirActivo(planes.buscar(planId));
        Instant ahora = Instant.now();
        suscripciones.findByUsuarioIdAndEstado(usuario.id(), EstadoSuscripcion.ACTIVA)
                .filter(s -> s.plan().id().equals(plan.id()) && !s.estaVencida(ahora))
                .ifPresent(s -> {
                    throw new ExcepcionApi(HttpStatus.CONFLICT, "PLAN_YA_ACTIVO", "Ya tienes este plan.");
                });
        reemplazarPendiente(usuario.id());
        suscripciones.saveAndFlush(Suscripcion.pendiente(usuario.id(), plan, ahora));
        return deUsuario(usuario);
    }

    @Transactional
    public MiSuscripcion cancelarSolicitud(Usuario solicitante) {
        Usuario usuario = bloquear(solicitante.id());
        reemplazarPendiente(usuario.id());
        return deUsuario(usuario);
    }

    /** Listado con búsqueda (nombre o correo), estado visible y plan. Filtra en memoria: escala académica. */
    public List<SuscripcionVista> listar(String texto, String estado, Long planId) {
        Instant ahora = Instant.now();
        List<Suscripcion> todas = suscripciones.findAllByOrderByCreadaDesc();
        Map<UUID, Usuario> personas = personas(todas.stream().map(Suscripcion::usuarioId).distinct().toList());
        String buscado = normalizar(texto);
        return todas.stream()
                .filter(s -> estado == null || estado.isBlank() || s.estadoVisible(ahora).equalsIgnoreCase(estado))
                .filter(s -> planId == null || s.plan().id().equals(planId))
                .map(s -> vista(s, personas.get(s.usuarioId()), ahora))
                .filter(v -> buscado.isEmpty() || normalizar(v.usuario() + " " + v.correo()).contains(buscado))
                .toList();
    }

    @Transactional
    public SuscripcionVista asignar(UUID usuarioId, Long planId) {
        if (usuarioId == null || planId == null) {
            throw new ExcepcionApi(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "Indica el usuario y el plan.");
        }
        Usuario usuario = bloquear(usuarioId);
        Plan plan = exigirActivo(planes.buscar(planId));
        Instant ahora = Instant.now();
        cancelarVigentes(usuarioId);
        Suscripcion nueva = suscripciones.saveAndFlush(Suscripcion.activa(usuarioId, plan, ahora));
        return vista(nueva, usuario, ahora);
    }

    @Transactional
    public SuscripcionVista activar(UUID suscripcionId) {
        Suscripcion s = buscar(suscripcionId);
        Usuario usuario = bloquear(s.usuarioId());
        s = buscar(suscripcionId); // releer ya con el usuario bloqueado
        if (s.estado() != EstadoSuscripcion.PENDIENTE) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "ESTADO_INVALIDO", "Solo se puede activar una solicitud pendiente.");
        }
        exigirActivo(s.plan());
        suscripciones.findByUsuarioIdAndEstado(s.usuarioId(), EstadoSuscripcion.ACTIVA).ifPresent(anterior -> {
            anterior.cancelar();
            suscripciones.saveAndFlush(anterior);
        });
        Instant ahora = Instant.now();
        s.activar(ahora);
        return vista(suscripciones.saveAndFlush(s), usuario, ahora);
    }

    @Transactional
    public SuscripcionVista renovar(UUID suscripcionId) {
        Suscripcion s = buscar(suscripcionId);
        Usuario usuario = bloquear(s.usuarioId());
        s = buscar(suscripcionId);
        if (s.estado() != EstadoSuscripcion.ACTIVA) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "ESTADO_INVALIDO", "Solo se puede renovar una suscripción activa o vencida.");
        }
        if (s.plan().esGratuito()) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "PLAN_GRATUITO", "El plan gratuito no vence: no necesita renovación.");
        }
        Instant ahora = Instant.now();
        s.renovar(ahora);
        return vista(suscripciones.saveAndFlush(s), usuario, ahora);
    }

    @Transactional
    public SuscripcionVista cancelar(UUID suscripcionId) {
        Suscripcion s = buscar(suscripcionId);
        Usuario usuario = bloquear(s.usuarioId());
        s = buscar(suscripcionId);
        if (s.estado() == EstadoSuscripcion.CANCELADA) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "ESTADO_INVALIDO", "La suscripción ya está cancelada.");
        }
        s.cancelar();
        return vista(suscripciones.saveAndFlush(s), usuario, Instant.now());
    }

    public Map<UUID, Suscripcion> activasDe(Collection<UUID> usuarioIds) {
        Map<UUID, Suscripcion> mapa = new HashMap<>();
        if (!usuarioIds.isEmpty()) {
            suscripciones.findByUsuarioIdInAndEstado(usuarioIds, EstadoSuscripcion.ACTIVA)
                    .forEach(s -> mapa.put(s.usuarioId(), s));
        }
        return mapa;
    }

    public Optional<Suscripcion> activaDe(UUID usuarioId) {
        return suscripciones.findByUsuarioIdAndEstado(usuarioId, EstadoSuscripcion.ACTIVA);
    }

    public List<Suscripcion> activas() {
        return suscripciones.findByEstado(EstadoSuscripcion.ACTIVA);
    }

    public long solicitudesPendientes() {
        return suscripciones.findByEstado(EstadoSuscripcion.PENDIENTE).size();
    }

    public long consultasDelCiclo(Suscripcion s) {
        return consumo.consultasDesde(s.usuarioId(), s.inicioDelCiclo(Instant.now()));
    }

    @Transactional
    public void eliminarDe(UUID usuarioId) {
        suscripciones.deleteByUsuarioId(usuarioId);
    }

    private Usuario bloquear(UUID usuarioId) {
        return usuarios.findWithLockById(usuarioId).orElseThrow(() ->
                new ExcepcionApi(HttpStatus.NOT_FOUND, "USUARIO_NO_ENCONTRADO", "No encontramos ese usuario."));
    }

    private Suscripcion buscar(UUID id) {
        return suscripciones.findById(id).orElseThrow(() ->
                new ExcepcionApi(HttpStatus.NOT_FOUND, "SUSCRIPCION_NO_ENCONTRADA", "No encontramos esa suscripción."));
    }

    private static Plan exigirActivo(Plan plan) {
        if (!plan.activo()) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "PLAN_INACTIVO", "Ese plan está desactivado y no se puede contratar.");
        }
        return plan;
    }

    private void reemplazarPendiente(UUID usuarioId) {
        suscripciones.findByUsuarioIdAndEstado(usuarioId, EstadoSuscripcion.PENDIENTE).ifPresent(p -> {
            p.cancelar();
            suscripciones.saveAndFlush(p);
        });
    }

    /** Cancela primero la activa y la pendiente (y fuerza el UPDATE) para liberar la clave única antes de insertar. */
    private void cancelarVigentes(UUID usuarioId) {
        for (EstadoSuscripcion estado : List.of(EstadoSuscripcion.ACTIVA, EstadoSuscripcion.PENDIENTE)) {
            suscripciones.findByUsuarioIdAndEstado(usuarioId, estado).ifPresent(s -> {
                s.cancelar();
                suscripciones.saveAndFlush(s);
            });
        }
    }

    private Map<UUID, Usuario> personas(Collection<UUID> ids) {
        Map<UUID, Usuario> mapa = new HashMap<>();
        usuarios.findAllById(ids).forEach(u -> mapa.put(u.id(), u));
        return mapa;
    }

    private static SuscripcionVista vista(Suscripcion s, Usuario u, Instant ahora) {
        Plan p = s.plan();
        return new SuscripcionVista(s.id(), s.usuarioId(), u == null ? null : u.nombre(), u == null ? null : u.correo(),
                p.id(), p.nombre(), p.precio(), p.moneda(), p.periodicidad(), s.estadoVisible(ahora), s.inicio(), s.vencimiento());
    }

    static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
