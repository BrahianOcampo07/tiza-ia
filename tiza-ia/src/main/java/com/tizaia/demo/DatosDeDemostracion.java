package com.tizaia.demo;

import com.tizaia.conversaciones.AutorMensaje;
import com.tizaia.conversaciones.Conversacion;
import com.tizaia.conversaciones.Mensaje;
import com.tizaia.conversaciones.RepositorioConversaciones;
import com.tizaia.conversaciones.ConsultaConsumida;
import com.tizaia.conversaciones.RepositorioConsumo;
import com.tizaia.conversaciones.RepositorioMensajes;
import com.tizaia.cuentas.Institucion;
import com.tizaia.cuentas.RepositorioInstituciones;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.suscripciones.Periodicidad;
import com.tizaia.suscripciones.Plan;
import com.tizaia.suscripciones.RepositorioPlanes;
import com.tizaia.suscripciones.RepositorioSuscripciones;
import com.tizaia.suscripciones.Suscripcion;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Datos de demostración para la sustentación. SOLO se cargan si se activa expresamente
 * ({@code TIZA_DEMO=true}); de otro modo esta clase no existe en la aplicación. Es idempotente: se puede
 * ejecutar en cada arranque sin duplicar nada.
 *
 * <p>Las cuentas están identificadas como demo (nombre «Demo · …», correo {@code @demo.tiza.invalid}) y NO tienen
 * contraseña: la aplicación no guarda contraseñas. Su identificador {@code pruebas|correo} solo corresponde al
 * inicio de sesión de pruebas (activo únicamente sin Auth0 y con {@code TIZA_AUTH0_LOGIN_DE_PRUEBAS=true}); con
 * Auth0 real nadie puede iniciar sesión con ellas.
 */
@Component
@ConditionalOnProperty(name = "tiza.demo.activo", havingValue = "true")
public class DatosDeDemostracion implements ApplicationRunner {
    private static final Logger registro = LoggerFactory.getLogger(DatosDeDemostracion.class);

    private static final String DOMINIO = "@demo.tiza.invalid";
    public static final String ADMIN = "administrador" + DOMINIO;
    public static final String GRATUITO = "usuario.gratuito" + DOMINIO;
    public static final String ACTIVO = "usuario.activo" + DOMINIO;
    public static final String VENCIDO = "usuario.vencido" + DOMINIO;
    public static final String SUSPENDIDO = "usuario.suspendido" + DOMINIO;
    public static final String LIMITADO = "usuario.limitado" + DOMINIO;

    private final RepositorioUsuarios usuarios;
    private final RepositorioInstituciones instituciones;
    private final RepositorioPlanes planes;
    private final RepositorioSuscripciones suscripciones;
    private final RepositorioConversaciones conversaciones;
    private final RepositorioMensajes mensajes;
    private final RepositorioConsumo consumo;
    private final TransactionTemplate transaccion;

    public DatosDeDemostracion(RepositorioUsuarios usuarios, RepositorioInstituciones instituciones, RepositorioPlanes planes,
                               RepositorioSuscripciones suscripciones, RepositorioConversaciones conversaciones,
                               RepositorioMensajes mensajes, RepositorioConsumo consumo, TransactionTemplate transaccion) {
        this.usuarios = usuarios;
        this.instituciones = instituciones;
        this.planes = planes;
        this.suscripciones = suscripciones;
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.consumo = consumo;
        this.transaccion = transaccion;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        registro.warn("Cargando DATOS DE DEMOSTRACIÓN (TIZA_DEMO=true). No lo uses en producción.");
        transaccion.executeWithoutResult(estado -> cargar());
    }

    private void cargar() {
        Instant ahora = Instant.now();
        Plan gratuito = planes.findByPredeterminadoTrue().orElseThrow();
        Plan basico = planes.findByNombreIgnoreCase("Básico").orElseThrow();
        Plan avanzado = planes.findByNombreIgnoreCase("Avanzado").orElseThrow();
        Plan prueba = planes.findByNombreIgnoreCase("Prueba demo").orElseGet(() -> planes.save(new Plan("Prueba demo",
                "Plan de demostración con un cupo de 3 consultas para mostrar el límite.", new BigDecimal("5000.00"), "COP",
                Periodicidad.MENSUAL, 3, List.of("Cupo reducido para la demostración"))));

        Usuario admin = crear(ADMIN, "Demo · Administrador", Rol.ADMIN);
        Usuario gratuitoU = crear(GRATUITO, "Demo · Usuario gratuito", Rol.USUARIO);
        Usuario activoU = crear(ACTIVO, "Demo · Usuario con plan Básico", Rol.USUARIO);
        Usuario vencidoU = crear(VENCIDO, "Demo · Usuario con plan vencido", Rol.USUARIO);
        Usuario suspendidoU = crear(SUSPENDIDO, "Demo · Usuario suspendido", Rol.USUARIO);
        Usuario limitadoU = crear(LIMITADO, "Demo · Usuario sin cupo", Rol.USUARIO);
        if (suspendidoU.estaActiva()) {
            suspendidoU.suspender();
            usuarios.save(suspendidoU);
        }

        suscribir(admin, gratuito, ahora);
        suscribir(gratuitoU, gratuito, ahora.minus(Duration.ofDays(3)));
        suscribir(activoU, basico, ahora.minus(Duration.ofDays(10)));
        suscribir(vencidoU, basico, ahora.minus(Duration.ofDays(40)));
        suscribir(suspendidoU, gratuito, ahora.minus(Duration.ofDays(20)));
        suscribir(limitadoU, prueba, ahora.minus(Duration.ofDays(2)));
        if (suscripciones.findByUsuarioIdOrderByCreadaDesc(gratuitoU.id()).size() == 1) {
            suscripciones.save(Suscripcion.pendiente(gratuitoU.id(), avanzado, ahora.minus(Duration.ofHours(2))));
        }

        consultasDeEjemplo(activoU, 2);
        consultasDeEjemplo(limitadoU, 3);
        registro.info("Datos de demostración listos: {} cuentas demo (sin contraseña).", 6);
    }

    private Usuario crear(String correo, String nombre, Rol rol) {
        String sub = "pruebas|" + correo;
        return usuarios.findBySub(sub).orElseGet(() -> {
            Usuario u = new Usuario(sub, nombre, correo, rol);
            Institucion institucion = instituciones.findByNombreIgnoreCase("I.E. Demostración")
                    .orElseGet(() -> instituciones.save(new Institucion("I.E. Demostración")));
            u.actualizarPerfil(nombre, institucion);
            return usuarios.save(u);
        });
    }

    private void suscribir(Usuario usuario, Plan plan, Instant inicio) {
        if (!suscripciones.existsByUsuarioId(usuario.id())) {
            suscripciones.save(Suscripcion.activa(usuario.id(), plan, inicio));
        }
    }

    private void consultasDeEjemplo(Usuario usuario, int cantidad) {
        if (!conversaciones.findByUsuarioIdOrderByActualizadaDesc(usuario.id()).isEmpty()) {
            return;
        }
        String[] preguntas = {
            "¿Qué pasos debo seguir antes de aplicar una sanción disciplinaria a un estudiante?",
            "¿Cómo debo informar a las familias sobre el uso de sus datos en la matrícula?",
            "¿Qué debo tener en cuenta al contratar un docente por horas?"};
        for (int i = 0; i < cantidad; i++) {
            Conversacion c = conversaciones.save(new Conversacion(usuario.id(), preguntas[i % preguntas.length]));
            mensajes.save(new Mensaje(c.id(), AutorMensaje.USUARIO, preguntas[i % preguntas.length]));
            consumo.save(new ConsultaConsumida(usuario.id()));
            mensajes.save(new Mensaje(c.id(), AutorMensaje.ASISTENTE,
                    "Respuesta de demostración: esta consulta es de ejemplo y no constituye asesoría jurídica."));
        }
    }
}
