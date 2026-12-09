package com.tizaia.auditoria;

import com.tizaia.api.Pagina;
import com.tizaia.api.Validaciones;
import com.tizaia.auditoria.Contratos.EntradaAuditoria;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro de auditoría de acciones administrativas. Solo agrega y consulta; no hay operaciones para editar ni borrar.
 * Un fallo al auditar un acceso denegado nunca debe ocultar la denegación, por eso se registra en una transacción aparte
 * y sus errores se anotan en el log sin propagarse.
 */
@Service
public class ServicioAuditoria {
    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final Logger LOG = LoggerFactory.getLogger(ServicioAuditoria.class);
    private static final String ORDEN_POR_DEFECTO = "momento";
    /** Columnas ordenables → propiedad de la entidad (lista blanca). */
    private static final Map<String, String> COLUMNAS = Map.of(
            "momento", "momento", "actor", "actorCorreo", "accion", "accion", "objetivo", "objetivo", "resultado", "resultado");

    private static final java.time.Duration INTERVALO_DENEGADOS = java.time.Duration.ofMinutes(1);

    private final RepositorioAuditoria repositorio;
    /** Último acceso denegado registrado por persona: evita que alguien sin permiso llene la tabla repitiendo peticiones. */
    private final java.util.concurrent.ConcurrentHashMap<UUID, Instant> ultimosDenegados = new java.util.concurrent.ConcurrentHashMap<>();

    public ServicioAuditoria(RepositorioAuditoria repositorio) {
        this.repositorio = repositorio;
    }

    /** Registra un hecho exitoso. Debe invocarse después de que la acción se completó. */
    @Transactional
    public void registrar(UUID actorId, String actorCorreo, AccionAuditoria accion, String objetivoId, String objetivo, String detalle) {
        repositorio.save(new RegistroAuditoria(actorId, actorCorreo, accion.name(), accion.entidad(), objetivoId, objetivo, detalle, "EXITO"));
    }

    /** Registra un acceso denegado en su propia transacción; no lanza excepciones. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarDenegado(UUID actorId, String actorCorreo, String detalle) {
        Instant ahora = Instant.now();
        if (actorId != null) {
            Instant previo = ultimosDenegados.get(actorId);
            if (previo != null && previo.plus(INTERVALO_DENEGADOS).isAfter(ahora)) {
                return;
            }
            ultimosDenegados.put(actorId, ahora);
        }
        try {
            repositorio.save(new RegistroAuditoria(actorId, actorCorreo, AccionAuditoria.ACCESO_DENEGADO.name(),
                    AccionAuditoria.ACCESO_DENEGADO.entidad(), null, null, detalle, "DENEGADO"));
        } catch (RuntimeException e) {
            LOG.warn("No se pudo registrar un acceso denegado en la auditoría", e);
        }
    }

    @Transactional(readOnly = true)
    public Pagina<EntradaAuditoria> listar(String texto, String accion, String resultado, LocalDate desde, LocalDate hasta,
                                           String orden, String direccion, Integer pagina, Integer tamano) {
        String columna = orden != null && COLUMNAS.containsKey(orden) ? orden : ORDEN_POR_DEFECTO;
        String sentido = "asc".equals(direccion) ? "asc" : "desc";
        int t = Pagina.tamanoValido(tamano);
        Specification<RegistroAuditoria> filtro = filtro(texto, accion, resultado, desde, hasta);
        long total = repositorio.count(filtro);
        int p = Pagina.paginaValida(pagina, total, t);
        Sort sort = Sort.by("asc".equals(sentido) ? Sort.Direction.ASC : Sort.Direction.DESC, COLUMNAS.get(columna))
                .and(Sort.by(Sort.Direction.DESC, "momento")).and(Sort.by("id"));
        List<EntradaAuditoria> filas = repositorio.findAll(filtro, PageRequest.of(p - 1, t, sort)).stream()
                .map(ServicioAuditoria::entrada).toList();
        return new Pagina<>(filas, p, t, total, Pagina.totalPaginas(total, t), columna, sentido);
    }

    private static Specification<RegistroAuditoria> filtro(String texto, String accion, String resultado, LocalDate desde, LocalDate hasta) {
        return (raiz, consulta, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (accion != null && !accion.isBlank()) {
                condiciones.add(cb.equal(raiz.get("accion"), validarAccion(accion)));
            }
            if (resultado != null && !resultado.isBlank()) {
                condiciones.add(cb.equal(raiz.get("resultado"), validarResultado(resultado)));
            }
            if (desde != null) {
                condiciones.add(cb.greaterThanOrEqualTo(raiz.<Instant>get("momento"), desde.atStartOfDay(ZONA).toInstant()));
            }
            if (hasta != null) {
                condiciones.add(cb.lessThan(raiz.<Instant>get("momento"), hasta.plusDays(1).atStartOfDay(ZONA).toInstant()));
            }
            if (texto != null && !texto.isBlank()) {
                String patron = "%" + escapar(texto.strip().toLowerCase(Locale.ROOT)) + "%";
                condiciones.add(cb.or(
                        cb.like(cb.lower(raiz.get("actorCorreo")), patron, '\\'),
                        cb.like(cb.lower(raiz.get("objetivo")), patron, '\\'),
                        cb.like(cb.lower(raiz.get("detalle")), patron, '\\')));
            }
            return cb.and(condiciones.toArray(new Predicate[0]));
        };
    }

    private static String validarAccion(String accion) {
        try {
            return AccionAuditoria.valueOf(accion.strip()).name();
        } catch (IllegalArgumentException e) {
            throw Validaciones.invalido("ACCION_INVALIDA", "La acción indicada no existe.");
        }
    }

    private static String validarResultado(String resultado) {
        String r = resultado.strip().toUpperCase(Locale.ROOT);
        if (!r.equals("EXITO") && !r.equals("DENEGADO")) {
            throw Validaciones.invalido("RESULTADO_INVALIDO", "El resultado debe ser EXITO o DENEGADO.");
        }
        return r;
    }

    /** Neutraliza los comodines de LIKE para que el texto buscado se trate como literal. */
    private static String escapar(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static EntradaAuditoria entrada(RegistroAuditoria r) {
        return new EntradaAuditoria(r.id(), r.momento(), r.actorCorreo(), r.accion(), AccionAuditoria.etiquetaDe(r.accion()),
                r.entidad(), r.objetivo(), r.detalle(), r.resultado());
    }
}
