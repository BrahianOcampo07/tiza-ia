package com.tizaia.suscripciones;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Planes, suscripciones y control de funcionalidades según el plan (RF-12): asignación administrativa, solicitudes,
 * vencimiento, límite de consultas (también con peticiones simultáneas) y restricciones de integridad de la base.
 */
@PruebaIntegracion
class SuscripcionesYPlanesTests {
    @Autowired
    MockMvc mvc;
    @Autowired
    RepositorioUsuarios usuarios;
    @Autowired
    RepositorioPlanes planes;
    @Autowired
    RepositorioSuscripciones suscripciones;
    @Autowired
    JdbcTemplate jdbc;

    private OidcLoginRequestPostProcessor nuevoAdmin() {
        String sub = subNuevo();
        usuarios.save(new Usuario(sub, "Administradora Planes", "pl-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        return sesion(sub);
    }

    private static String planJson(String nombre, int precio, int limite) {
        return "{\"nombre\":\"%s\",\"descripcion\":\"Plan de prueba\",\"precio\":%d,\"moneda\":\"COP\",\"periodicidad\":\"MENSUAL\",\"limiteConsultas\":%d,\"beneficios\":[\"Uno\",\"Dos\"]}"
                .formatted(nombre, precio, limite);
    }

    private static String nombreUnico() {
        return "Plan-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private long crearPlan(OidcLoginRequestPostProcessor admin, int precio, int limite) throws Exception {
        String cuerpo = mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(nombreUnico(), precio, limite)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(cuerpo, "$.id")).longValue();
    }

    private UUID registrar(String sub) throws Exception {
        mvc.perform(get("/api/yo").with(sesion(sub))).andExpect(status().isOk());
        return usuarios.findBySub(sub).orElseThrow().id();
    }

    private void asignar(OidcLoginRequestPostProcessor admin, UUID usuario, long plan) throws Exception {
        mvc.perform(post("/api/admin/suscripciones").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioId\":\"%s\",\"planId\":%d}".formatted(usuario, plan))).andExpect(status().isCreated());
    }

    private void consultar(OidcLoginRequestPostProcessor usuario, String texto, int estadoEsperado) throws Exception {
        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json(texto)))
                .andExpect(status().is(estadoEsperado));
    }

    @Test
    @DisplayName("El administrador crea, edita y desactiva planes; el cambio se refleja en la página pública de planes")
    void gestionDePlanes() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String nombre = nombreUnico();
        String cuerpo = mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(nombre, 45000, 80)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.beneficios.length()").value(2)).andExpect(jsonPath("$.usuarios").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long id = ((Number) JsonPath.read(cuerpo, "$.id")).longValue();

        mvc.perform(get("/planes")).andExpect(status().isOk()).andExpect(content().string(containsString(nombre)))
                .andExpect(content().string(containsString("$45.000")));

        mvc.perform(put("/api/admin/planes/" + id).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(planJson(nombre, 52000, 90)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.limiteConsultas").value(90));
        mvc.perform(get("/planes")).andExpect(content().string(containsString("$52.000")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("$45.000"))));

        mvc.perform(put("/api/admin/planes/" + id + "/activo").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"activo\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        mvc.perform(get("/planes")).andExpect(content().string(org.hamcrest.Matchers.not(containsString(nombre))));
        mvc.perform(get("/api/admin/planes").with(admin)).andExpect(jsonPath("$[?(@.id==" + id + ")].activo").value(false));
    }

    @Test
    @DisplayName("Un plan se valida en el servidor: datos inválidos, nombre duplicado y plan gratuito protegido")
    void validacionDePlanes() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String[] invalidos = {
            planJson("A", 1000, 10),
            planJson("Plan'; DROP TABLE plan;--", 1000, 10),
            planJson(nombreUnico(), -5, 10),
            planJson(nombreUnico(), 1000, 0),
            planJson(nombreUnico(), 1000, 100001),
            "{\"nombre\":\"" + nombreUnico() + "\",\"descripcion\":\"x\",\"precio\":1,\"moneda\":\"EUR\",\"periodicidad\":\"MENSUAL\",\"limiteConsultas\":5}",
        };
        for (String cuerpo : invalidos) {
            mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"" + nombreUnico() + "\",\"descripcion\":\"x\",\"precio\":1,\"moneda\":\"COP\",\"periodicidad\":\"SEMANAL\",\"limiteConsultas\":5}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(planJson("Básico", 1000, 10))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.codigo").value("PLAN_DUPLICADO"));

        long gratuito = planes.findByPredeterminadoTrue().orElseThrow().id();
        mvc.perform(put("/api/admin/planes/" + gratuito + "/activo").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"activo\":false}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.codigo").value("PLAN_PREDETERMINADO"));
        mvc.perform(put("/api/admin/planes/99999").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(planJson(nombreUnico(), 1000, 10))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Cuando el administrador asigna un plan, el cambio se refleja en la cuenta del usuario y queda una sola suscripción activa")
    void asignarPlanSeReflejaEnLaCuenta() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        UUID id = registrar(sub);
        long basico = planes.findByNombreIgnoreCase("Básico").orElseThrow().id();

        asignar(admin, id, basico);
        mvc.perform(get("/api/suscripcion").with(sesion(sub))).andExpect(jsonPath("$.plan.nombre").value("Básico"))
                .andExpect(jsonPath("$.estado").value("ACTIVA")).andExpect(jsonPath("$.plan.limiteConsultas").value(100))
                .andExpect(jsonPath("$.vencimiento").isNotEmpty());
        mvc.perform(get("/app/ajustes/suscripcion").with(sesion(sub))).andExpect(content().string(containsString("Básico")));

        asignar(admin, id, planes.findByPredeterminadoTrue().orElseThrow().id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suscripcion WHERE usuario_id = ? AND estado = 'ACTIVA'", Integer.class, id)).isEqualTo(1);
        mvc.perform(get("/api/admin/suscripciones").param("q", sub.substring(sub.length() - 6)).with(admin))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    @DisplayName("El usuario solicita un plan (queda pendiente), no puede activarlo y el administrador lo activa")
    void solicitudDePlan() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = sesion(sub);
        registrar(sub);
        long avanzado = planes.findByNombreIgnoreCase("Avanzado").orElseThrow().id();

        mvc.perform(post("/api/suscripcion/solicitud").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":" + avanzado + "}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.planSolicitado.nombre").value("Avanzado"))
                .andExpect(jsonPath("$.plan.nombre").value("Gratuito"));

        String id = suscripciones.findByUsuarioIdAndEstado(usuarios.findBySub(sub).orElseThrow().id(), EstadoSuscripcion.PENDIENTE)
                .orElseThrow().id().toString();
        mvc.perform(post("/api/admin/suscripciones/" + id + "/activar").with(usuario).with(csrf())).andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/suscripciones/" + id + "/activar").with(admin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVA"));
        mvc.perform(get("/api/suscripcion").with(usuario)).andExpect(jsonPath("$.plan.nombre").value("Avanzado"))
                .andExpect(jsonPath("$.planSolicitado").doesNotExist());
        mvc.perform(post("/api/suscripcion/solicitud").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"planId\":" + avanzado + "}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.codigo").value("PLAN_YA_ACTIVO"));
    }

    @Test
    @DisplayName("El usuario puede cancelar su solicitud pendiente; solo existe una solicitud pendiente a la vez")
    void cancelarSolicitud() throws Exception {
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = sesion(sub);
        registrar(sub);
        long basico = planes.findByNombreIgnoreCase("Básico").orElseThrow().id();
        long avanzado = planes.findByNombreIgnoreCase("Avanzado").orElseThrow().id();
        for (long plan : new long[] {basico, avanzado}) {
            mvc.perform(post("/api/suscripcion/solicitud").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"planId\":" + plan + "}")).andExpect(status().isCreated());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suscripcion WHERE usuario_id = ? AND estado = 'PENDIENTE'", Integer.class,
                usuarios.findBySub(sub).orElseThrow().id())).isEqualTo(1);
        mvc.perform(delete("/api/suscripcion/solicitud").with(usuario).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.planSolicitado").doesNotExist());
    }

    @Test
    @DisplayName("No se puede contratar un plan desactivado, pero las suscripciones existentes se conservan")
    void planDesactivado() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        long plan = crearPlan(admin, 9000, 50);
        UUID quien = registrar(subNuevo());
        asignar(admin, quien, plan);

        mvc.perform(put("/api/admin/planes/" + plan + "/activo").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"activo\":false}")).andExpect(status().isOk());

        UUID otro = registrar(subNuevo());
        mvc.perform(post("/api/admin/suscripciones").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioId\":\"%s\",\"planId\":%d}".formatted(otro, plan))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.codigo").value("PLAN_INACTIVO"));
        assertThat(suscripciones.findByUsuarioIdAndEstado(quien, EstadoSuscripcion.ACTIVA)).isPresent();
        mvc.perform(get("/api/admin/planes").with(admin)).andExpect(jsonPath("$[?(@.id==" + plan + ")].usuarios").value(1));
    }

    @Test
    @DisplayName("La base de datos impide dos suscripciones activas del mismo usuario")
    void unaSolaSuscripcionActivaEnLaBase() throws Exception {
        UUID id = registrar(subNuevo());
        long plan = planes.findByNombreIgnoreCase("Básico").orElseThrow().id();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO suscripcion (id, usuario_id, plan_id, estado, inicio, creada, clave_vigencia) "
                + "VALUES (?, ?, ?, 'ACTIVA', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)", UUID.randomUUID(), id, plan, id + ":ACTIVA"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO suscripcion (id, usuario_id, plan_id, estado, inicio, creada) "
                + "VALUES (?, ?, ?, 'SUSPENDIDA', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", UUID.randomUUID(), id, plan))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Renovar y cancelar: el estado de la suscripción es independiente del de la cuenta")
    void renovarYCancelar() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        UUID id = registrar(sub);
        asignar(admin, id, planes.findByNombreIgnoreCase("Básico").orElseThrow().id());
        Suscripcion s = suscripciones.findByUsuarioIdAndEstado(id, EstadoSuscripcion.ACTIVA).orElseThrow();
        Instant antes = s.vencimiento();

        mvc.perform(post("/api/admin/suscripciones/" + s.id() + "/renovar").with(admin).with(csrf())).andExpect(status().isOk());
        assertThat(suscripciones.findById(s.id()).orElseThrow().vencimiento()).isAfter(antes);

        mvc.perform(post("/api/admin/suscripciones/" + s.id() + "/cancelar").with(admin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));
        assertThat(usuarios.findById(id).orElseThrow().estaActiva()).isTrue();
        mvc.perform(post("/api/admin/suscripciones/" + s.id() + "/cancelar").with(admin).with(csrf())).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/suscripciones/" + s.id() + "/renovar").with(admin).with(csrf())).andExpect(status().isConflict());
        consultarYVerCodigo(sesion(sub), "SIN_PLAN");
    }

    private void consultarYVerCodigo(OidcLoginRequestPostProcessor usuario, String codigo) throws Exception {
        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("Una consulta")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value(codigo));
    }

    @Test
    @DisplayName("Al alcanzar el límite del plan se restringen nuevas consultas, con un mensaje claro; un plan mayor las restablece")
    void limiteDeConsultas() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        long pequeno = crearPlan(admin, 1000, 2);
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = sesion(sub);
        UUID id = registrar(sub);
        asignar(admin, id, pequeno);

        consultar(usuario, "Primera consulta", 201);
        consultar(usuario, "Segunda consulta", 201);
        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("Tercera")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("LIMITE_ALCANZADO"))
                .andExpect(jsonPath("$.error.mensaje").value(containsString("límite de 2 consultas")));
        mvc.perform(get("/api/suscripcion").with(usuario)).andExpect(jsonPath("$.usadas").value(2))
                .andExpect(jsonPath("$.restantes").value(0)).andExpect(jsonPath("$.puedeConsultar").value(false))
                .andExpect(jsonPath("$.aviso").value(containsString("límite")));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversacion WHERE usuario_id = ?", Integer.class, id)).isEqualTo(2);

        asignar(admin, id, planes.findByNombreIgnoreCase("Básico").orElseThrow().id());
        consultar(usuario, "Ahora sí", 201);
    }

    @Test
    @DisplayName("Una suscripción vencida restringe las consultas con un aviso; renovarla las restablece")
    void suscripcionVencida() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = sesion(sub);
        UUID id = registrar(sub);
        asignar(admin, id, planes.findByNombreIgnoreCase("Básico").orElseThrow().id());
        consultar(usuario, "Antes de vencer", 201);

        jdbc.update("UPDATE suscripcion SET inicio = ?, vencimiento = ? WHERE usuario_id = ? AND estado = 'ACTIVA'",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(40), OffsetDateTime.now(ZoneOffset.UTC).minusDays(10), id);

        mvc.perform(post("/api/conversaciones").with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json("Después")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("SUSCRIPCION_VENCIDA"));
        mvc.perform(get("/api/suscripcion").with(usuario)).andExpect(jsonPath("$.estado").value("VENCIDA"))
                .andExpect(jsonPath("$.puedeConsultar").value(false));
        mvc.perform(get("/api/admin/suscripciones").param("estado", "VENCIDA").param("q", sub.substring(sub.length() - 6)).with(admin))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].estado").value("VENCIDA"));

        String idSuscripcion = suscripciones.findByUsuarioIdAndEstado(id, EstadoSuscripcion.ACTIVA).orElseThrow().id().toString();
        mvc.perform(post("/api/admin/suscripciones/" + idSuscripcion + "/renovar").with(admin).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVA"));
        consultar(usuario, "Ya renovada", 201);
    }

    @Test
    @DisplayName("Con peticiones simultáneas nadie supera el límite: solo se aceptan tantas consultas como cupo hay")
    void limiteConPeticionesSimultaneas() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        long plan = crearPlan(admin, 1000, 3);
        String sub = subNuevo();
        OidcLoginRequestPostProcessor usuario = sesion(sub);
        UUID id = registrar(sub);
        asignar(admin, id, plan);

        ExecutorService hilos = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> resultados = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String texto = "Consulta simultánea " + i;
                Callable<Integer> envio = () -> mvc.perform(post("/api/conversaciones").with(usuario).with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content(json(texto)))
                        .andReturn().getResponse().getStatus();
                resultados.add(hilos.submit(envio));
            }
            int aceptadas = 0;
            int rechazadas = 0;
            for (Future<Integer> r : resultados) {
                int estado = r.get();
                if (estado == 201) aceptadas++;
                else if (estado == 403) rechazadas++;
            }
            assertThat(aceptadas).as("consultas aceptadas").isEqualTo(3);
            assertThat(rechazadas).as("consultas rechazadas por límite").isEqualTo(5);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conversacion WHERE usuario_id = ?", Integer.class, id)).isEqualTo(3);
    }

    @Test
    @DisplayName("Un usuario solo ve su propia suscripción: no hay ruta con identificador y el cupo no lo decide el cliente")
    void aislamientoDeSuscripciones() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String subA = subNuevo();
        String subB = subNuevo();
        UUID idA = registrar(subA);
        registrar(subB);
        asignar(admin, idA, planes.findByNombreIgnoreCase("Avanzado").orElseThrow().id());

        mvc.perform(get("/api/suscripcion").with(sesion(subB))).andExpect(jsonPath("$.plan.nombre").value("Gratuito"));
        mvc.perform(get("/api/suscripcion").param("usuarioId", idA.toString()).with(sesion(subB)))
                .andExpect(jsonPath("$.plan.nombre").value("Gratuito"));
        mvc.perform(post("/api/suscripcion/solicitud").with(sesion(subB)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"planId\":" + planes.findByNombreIgnoreCase("Avanzado").orElseThrow().id() + ",\"usuarioId\":\"" + idA + "\",\"estado\":\"ACTIVA\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.plan.nombre").value("Gratuito"));
        assertThat(suscripciones.findByUsuarioIdAndEstado(idA, EstadoSuscripcion.PENDIENTE)).isEmpty();
    }

    @Test
    @DisplayName("Las rutas de suscripción exigen sesión")
    void exigenSesion() throws Exception {
        mvc.perform(get("/api/suscripcion")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/suscripcion/solicitud").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/app/ajustes/suscripcion")).andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("Los precios salen de una sola fuente: la página de planes, la del usuario y la del administrador muestran lo mismo")
    void precioUnico() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String nombre = nombreUnico();
        mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(planJson(nombre, 33300, 7))).andExpect(status().isCreated());
        String sub = subNuevo();
        registrar(sub);
        for (String pagina : new String[] {"/planes"}) {
            mvc.perform(get(pagina)).andExpect(content().string(containsString("$33.300")));
        }
        mvc.perform(get("/app/ajustes/suscripcion").with(sesion(sub))).andExpect(content().string(containsString("$33.300")));
        mvc.perform(get("/admin/suscripciones").param("pestana", "planes").with(admin)).andExpect(content().string(containsString("$33.300")));
    }

    @Test
    @DisplayName("Dominio: vencimiento, renovación y ciclo de consumo de una suscripción")
    void reglasDeDominio() {
        Plan mensual = new Plan("Dominio", "d", new java.math.BigDecimal("1000"), "COP", Periodicidad.MENSUAL, 10, List.of());
        Plan gratuito = new Plan("Libre", "d", java.math.BigDecimal.ZERO, "COP", Periodicidad.MENSUAL, 10, List.of());
        Instant inicio = Instant.parse("2026-01-15T10:00:00Z");

        Suscripcion s = Suscripcion.activa(UUID.randomUUID(), mensual, inicio);
        assertThat(s.vencimiento()).isEqualTo(Instant.parse("2026-02-15T10:00:00Z"));
        assertThat(s.estadoVisible(inicio.plus(Duration.ofDays(10)))).isEqualTo("ACTIVA");
        assertThat(s.estadoVisible(inicio.plus(Duration.ofDays(40)))).isEqualTo("VENCIDA");
        assertThat(s.inicioDelCiclo(Instant.parse("2026-03-20T00:00:00Z"))).isEqualTo(Instant.parse("2026-03-15T10:00:00Z"));
        assertThat(s.finDelCiclo(Instant.parse("2026-03-20T00:00:00Z"))).isEqualTo(Instant.parse("2026-04-15T10:00:00Z"));

        s.renovar(Instant.parse("2026-02-01T00:00:00Z"));
        assertThat(s.vencimiento()).isEqualTo(Instant.parse("2026-03-15T10:00:00Z"));
        Instant tarde = Instant.parse("2026-06-01T00:00:00Z");
        s.renovar(tarde);
        assertThat(s.inicio()).isEqualTo(tarde);
        assertThat(s.vencimiento()).isEqualTo(Instant.parse("2026-07-01T00:00:00Z"));

        Suscripcion libre = Suscripcion.activa(UUID.randomUUID(), gratuito, inicio);
        assertThat(libre.vencimiento()).isNull();
        assertThat(libre.estadoVisible(inicio.plus(Duration.ofDays(900)))).isEqualTo("ACTIVA");

        Suscripcion pendiente = Suscripcion.pendiente(UUID.randomUUID(), mensual, inicio);
        assertThat(pendiente.estado()).isEqualTo(EstadoSuscripcion.PENDIENTE);
        pendiente.cancelar();
        assertThat(pendiente.estado()).isEqualTo(EstadoSuscripcion.CANCELADA);
        assertThat(pendiente.estadoVisible(inicio)).isEqualTo("CANCELADA");
    }
}
