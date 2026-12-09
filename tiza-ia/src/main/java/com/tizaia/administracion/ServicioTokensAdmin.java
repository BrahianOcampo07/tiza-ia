package com.tizaia.administracion;

import com.tizaia.administracion.ContratosTokens.ConsumoDia;
import com.tizaia.administracion.ContratosTokens.DetalleTokens;
import com.tizaia.administracion.ContratosTokens.MovimientoAdmin;
import com.tizaia.administracion.ContratosTokens.ResumenTokens;
import com.tizaia.administracion.ContratosTokens.UsoUsuario;
import com.tizaia.administracion.ContratosTokens.UsuarioConsumo;
import com.tizaia.api.ExcepcionApi;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.ServicioSuscripciones;
import com.tizaia.suscripciones.Suscripcion;
import com.tizaia.tokens.Contratos.MovimientoVista;
import com.tizaia.tokens.MovimientoTokens;
import com.tizaia.tokens.PropiedadesTokens;
import com.tizaia.tokens.RepositorioMovimientosTokens.Totales;
import com.tizaia.tokens.ServicioTokens;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tokens en la administración: cupos por plan (se editan con el plan), consumo individual y global, tokens adicionales
 * por usuario, costos estimados e historial de movimientos. Quien llama ya comprobó el rol ADMIN en la base de datos.
 */
@Service
public class ServicioTokensAdmin {
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final BigDecimal MILLON = new BigDecimal(1_000_000);
    private static final int DIAS_GRAFICA = 30;
    private static final int TOP_USUARIOS = 10;
    private static final int MAXIMO_USUARIOS = 200;
    private static final int HISTORIAL = 50;

    private final ServicioTokens tokens;
    private final ServicioSuscripciones suscripciones;
    private final RepositorioUsuarios usuarios;

    public ServicioTokensAdmin(ServicioTokens tokens, ServicioSuscripciones suscripciones, RepositorioUsuarios usuarios) {
        this.tokens = tokens;
        this.suscripciones = suscripciones;
        this.usuarios = usuarios;
    }

    public ResumenTokens resumen() {
        Instant ahora = Instant.now();
        Instant inicioMes = LocalDate.now(ZONA).withDayOfMonth(1).atStartOfDay(ZONA).toInstant();
        Totales mes = tokens.totalesDesde(inicioMes);
        Totales historico = tokens.totalesDesde(Instant.EPOCH);
        List<ConsumoDia> porDia = tokens.porDia(ahora.minusSeconds(DIAS_GRAFICA * 86_400L)).stream()
                .map(d -> new ConsumoDia(d.getDia(), d.getEntrada(), d.getSalida())).toList();
        List<com.tizaia.tokens.RepositorioMovimientosTokens.SumaUsuario> top = tokens.topUsuarios(inicioMes, TOP_USUARIOS);
        Map<UUID, Usuario> personas = personas(top.stream().map(t -> t.getUsuarioId()).toList());
        List<UsuarioConsumo> topUsuarios = top.stream().map(t -> new UsuarioConsumo(t.getUsuarioId(),
                nombre(personas.get(t.getUsuarioId())), t.getEntrada(), t.getSalida(), t.getConsultas(),
                costo(t.getEntrada(), t.getSalida()))).toList();
        PropiedadesTokens p = tokens.propiedades();
        return new ResumenTokens(inicioMes, mes.getEntrada(), mes.getSalida(), mes.getMovimientos(),
                costo(mes.getEntrada(), mes.getSalida()), historico.getEntrada() + historico.getSalida(),
                costo(historico.getEntrada(), historico.getSalida()), p.tarifaEntradaPorMillon(), p.tarifaSalidaPorMillon(),
                porDia, topUsuarios);
    }

    public List<UsoUsuario> usuarios(String texto) {
        String buscado = normalizar(texto);
        List<Usuario> filtrados = usuarios.findAllByOrderByCreadoAsc().stream()
                .filter(u -> buscado.isEmpty() || normalizar(u.nombre() + " " + u.correo()).contains(buscado))
                .limit(MAXIMO_USUARIOS).toList();
        Map<UUID, Suscripcion> activas = suscripciones.activasDe(filtrados.stream().map(Usuario::id).toList());
        Instant ahora = Instant.now();
        return filtrados.stream().map(u -> uso(u, activas.get(u.id()), ahora)).toList();
    }

    public DetalleTokens detalle(UUID usuarioId) {
        Usuario u = buscar(usuarioId);
        Suscripcion s = suscripciones.activaDe(usuarioId).orElse(null);
        List<MovimientoVista> historial = tokens.historialDe(usuarioId, HISTORIAL).stream().map(MovimientoVista::de).toList();
        return new DetalleTokens(uso(u, s, Instant.now()), historial);
    }

    @Transactional
    public MovimientoAdmin asignar(UUID adminId, UUID usuarioId, Long cantidad, String nota) {
        Usuario u = usuarios.findWithLockById(usuarioId).orElseThrow(ServicioTokensAdmin::noEncontrado);
        Optional<Suscripcion> activa = suscripciones.activaDe(usuarioId).filter(s -> !s.estaVencida(Instant.now()));
        if (activa.isEmpty()) {
            throw new ExcepcionApi(HttpStatus.CONFLICT, "SIN_PLAN_VIGENTE",
                    "El usuario no tiene un plan vigente: asígnale o renueva un plan antes de darle tokens.");
        }
        MovimientoTokens m = tokens.asignar(usuarioId, adminId, cantidad, nota);
        return new MovimientoAdmin(MovimientoVista.de(m), u.id(), nombre(u));
    }

    public List<MovimientoAdmin> movimientos() {
        List<MovimientoTokens> lista = tokens.historialGlobal(HISTORIAL);
        Map<UUID, Usuario> personas = personas(lista.stream().map(MovimientoTokens::usuarioId).distinct().toList());
        return lista.stream().map(m -> new MovimientoAdmin(MovimientoVista.de(m), m.usuarioId(), nombre(personas.get(m.usuarioId())))).toList();
    }

    private UsoUsuario uso(Usuario u, Suscripcion activa, Instant ahora) {
        boolean vigente = activa != null && !activa.estaVencida(ahora);
        ServicioTokens.Cupo c = vigente ? suscripciones.cupoDe(activa) : null;
        return new UsoUsuario(u.id(), u.nombre(), u.correo(), activa == null ? null : activa.plan().nombre(), !u.estaActiva(),
                c == null ? 0 : c.limitePlan(), c == null ? 0 : c.extra(), c == null ? 0 : c.limite(),
                c == null ? 0 : c.consumido(), c == null ? 0 : c.entrada(), c == null ? 0 : c.salida(),
                c == null ? 0 : c.saldo(), c == null ? 0 : c.porcentaje(), c == null ? null : c.renovacion());
    }

    BigDecimal costo(long entrada, long salida) {
        PropiedadesTokens p = tokens.propiedades();
        return BigDecimal.valueOf(entrada).multiply(p.tarifaEntradaPorMillon())
                .add(BigDecimal.valueOf(salida).multiply(p.tarifaSalidaPorMillon()))
                .divide(MILLON, 4, RoundingMode.HALF_UP);
    }

    private Usuario buscar(UUID id) {
        return usuarios.findById(id).orElseThrow(ServicioTokensAdmin::noEncontrado);
    }

    private Map<UUID, Usuario> personas(List<UUID> ids) {
        Map<UUID, Usuario> mapa = new HashMap<>();
        usuarios.findAllById(ids).forEach(u -> mapa.put(u.id(), u));
        return mapa;
    }

    private static String nombre(Usuario u) {
        return u == null ? "Cuenta eliminada" : u.nombre();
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
