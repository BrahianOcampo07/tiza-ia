package com.tizaia.suscripciones;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.api.Validaciones;
import com.tizaia.suscripciones.Contratos.PlanVista;
import com.tizaia.suscripciones.Contratos.SolicitudPlan;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicioPlanes {
    private static final Pattern NOMBRE = Pattern.compile("^[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} .+/-]*$");
    private static final Set<String> MONEDAS = Set.of("COP", "USD");
    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("999999999");
    static final int LIMITE_MAXIMO = 100_000;
    static final long TOKENS_MINIMOS = 1_000;
    static final long TOKENS_MAXIMOS = 1_000_000_000L;
    private static final int BENEFICIOS_MAXIMOS = 10;

    private final RepositorioPlanes planes;
    private final RepositorioSuscripciones suscripciones;

    public ServicioPlanes(RepositorioPlanes planes, RepositorioSuscripciones suscripciones) {
        this.planes = planes;
        this.suscripciones = suscripciones;
    }

    public List<PlanVista> listar() {
        return planes.findAllByOrderByPrecioAscNombreAsc().stream().map(this::vista).toList();
    }

    public List<PlanVista> activos() {
        return planes.findByActivoTrueOrderByPrecioAscNombreAsc().stream().map(this::vista).toList();
    }

    @Transactional
    public PlanVista crear(SolicitudPlan solicitud) {
        Datos d = validar(solicitud);
        exigirNombreLibre(d.nombre(), null);
        Plan plan = new Plan(d.nombre(), d.descripcion(), d.precio(), d.moneda(), d.periodicidad(), d.limite(), d.tokens(), d.beneficios());
        plan.fijarGeneraDocumentos(Boolean.TRUE.equals(solicitud.generaDocumentos()));
        return vista(guardar(plan));
    }

    @Transactional
    public PlanVista editar(long id, SolicitudPlan solicitud) {
        Plan plan = buscar(id);
        Datos d = validar(solicitud);
        exigirNombreLibre(d.nombre(), id);
        plan.actualizar(d.nombre(), d.descripcion(), d.precio(), d.moneda(), d.periodicidad(), d.limite(), d.tokens(), d.beneficios());
        if (solicitud.generaDocumentos() != null) {
            plan.fijarGeneraDocumentos(solicitud.generaDocumentos());
        }
        return vista(guardar(plan));
    }

    /** Desactivar un plan no toca las suscripciones existentes; solo impide contratarlo de nuevo. */
    @Transactional
    public PlanVista fijarActivo(long id, boolean activo) {
        Plan plan = buscar(id);
        if (!activo && plan.esPredeterminado()) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "PLAN_PREDETERMINADO",
                    "El plan gratuito se asigna a las cuentas nuevas y no se puede desactivar.");
        }
        plan.fijarActivo(activo);
        return vista(planes.save(plan));
    }

    java.util.Optional<Plan> predeterminado() {
        return planes.findByPredeterminadoTrue();
    }

    public Plan buscar(long id) {
        return planes.findById(id).orElseThrow(() ->
                new ExcepcionApi(HttpStatus.NOT_FOUND, "PLAN_NO_ENCONTRADO", "No encontramos ese plan."));
    }

    PlanVista vista(Plan p) {
        long usuarios = suscripciones.countByPlanIdAndEstado(p.id(), EstadoSuscripcion.ACTIVA);
        return new PlanVista(p.id(), p.nombre(), p.descripcion(), p.precio(), p.moneda(), p.periodicidad(),
                p.limiteConsultas(), p.limiteTokens(), p.beneficios(), p.activo(), p.esPredeterminado(), usuarios, p.generaDocumentos());
    }

    private Plan guardar(Plan plan) {
        try {
            return planes.saveAndFlush(plan);
        } catch (DataIntegrityViolationException e) {
            throw nombreRepetido(); // dos altas simultáneas con el mismo nombre
        }
    }

    private void exigirNombreLibre(String nombre, Long idPropio) {
        planes.findByNombreIgnoreCase(nombre).filter(p -> !p.id().equals(idPropio)).ifPresent(p -> {
            throw nombreRepetido();
        });
    }

    private static ExcepcionApi nombreRepetido() {
        return new ExcepcionApi(HttpStatus.CONFLICT, "PLAN_DUPLICADO", "Ya existe un plan con ese nombre.");
    }

    private record Datos(String nombre, String descripcion, BigDecimal precio, String moneda, Periodicidad periodicidad,
                         int limite, long tokens, List<String> beneficios) {
    }

    private static Datos validar(SolicitudPlan s) {
        String nombre = Validaciones.limpiar(s.nombre());
        if (nombre.length() < 3 || nombre.length() > 60 || !NOMBRE.matcher(nombre).matches()) {
            throw Validaciones.invalido("PLAN_NOMBRE_INVALIDO",
                    "El nombre del plan debe tener entre 3 y 60 caracteres: letras, números, espacios y . + / -");
        }
        String descripcion = Validaciones.limpiar(s.descripcion());
        if (descripcion.isEmpty() || descripcion.length() > 300) {
            throw Validaciones.invalido("PLAN_DESCRIPCION_INVALIDA", "La descripción es obligatoria y admite hasta 300 caracteres.");
        }
        Validaciones.textoLibre(descripcion, "PLAN_DESCRIPCION_INVALIDA", "La descripción es obligatoria.");
        if (s.precio() == null || s.precio().signum() < 0 || s.precio().compareTo(PRECIO_MAXIMO) > 0) {
            throw Validaciones.invalido("PLAN_PRECIO_INVALIDO", "El precio debe ser un número entre 0 y 999.999.999.");
        }
        String moneda = s.moneda() == null ? "" : s.moneda().strip().toUpperCase(java.util.Locale.ROOT);
        if (!MONEDAS.contains(moneda)) {
            throw Validaciones.invalido("PLAN_MONEDA_INVALIDA", "La moneda debe ser COP o USD.");
        }
        if (s.periodicidad() == null) {
            throw Validaciones.invalido("PLAN_PERIODICIDAD_INVALIDA", "Elige la periodicidad: mensual o anual.");
        }
        if (s.limiteConsultas() == null || s.limiteConsultas() < 1 || s.limiteConsultas() > LIMITE_MAXIMO) {
            throw Validaciones.invalido("PLAN_LIMITE_INVALIDO", "El límite de consultas debe estar entre 1 y " + LIMITE_MAXIMO + ".");
        }
        long tokens = s.limiteTokens() == null ? s.limiteConsultas() * Plan.TOKENS_POR_CONSULTA : s.limiteTokens();
        if (tokens < TOKENS_MINIMOS || tokens > TOKENS_MAXIMOS) {
            throw Validaciones.invalido("PLAN_TOKENS_INVALIDOS",
                    "El cupo de tokens debe estar entre " + TOKENS_MINIMOS + " y " + TOKENS_MAXIMOS + ".");
        }
        List<String> beneficios = new ArrayList<>();
        for (String b : s.beneficios() == null ? List.<String>of() : s.beneficios()) {
            String limpio = Validaciones.limpiar(b);
            if (limpio.isEmpty()) {
                continue;
            }
            if (limpio.length() > 120) {
                throw Validaciones.invalido("PLAN_BENEFICIO_INVALIDO", "Cada beneficio admite hasta 120 caracteres.");
            }
            Validaciones.textoLibre(limpio, "PLAN_BENEFICIO_INVALIDO", "Beneficio vacío.");
            beneficios.add(limpio);
        }
        if (beneficios.size() > BENEFICIOS_MAXIMOS) {
            throw Validaciones.invalido("PLAN_BENEFICIO_INVALIDO", "Un plan admite hasta " + BENEFICIOS_MAXIMOS + " beneficios.");
        }
        return new Datos(nombre, descripcion, s.precio().setScale(2, RoundingMode.HALF_UP), moneda, s.periodicidad(),
                s.limiteConsultas(), tokens, beneficios);
    }
}
