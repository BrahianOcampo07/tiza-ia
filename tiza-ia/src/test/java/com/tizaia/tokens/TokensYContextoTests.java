package com.tizaia.tokens;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static com.tizaia.AyudaPruebas.subNuevo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tizaia.PruebaIntegracion;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.ClienteIA;
import com.tizaia.ia.ErrorIa;
import com.tizaia.ia.Instrucciones;
import com.tizaia.ia.RespuestaIa;
import com.tizaia.ia.Turno;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@PruebaIntegracion
@TestPropertySource(properties = {"tiza.contexto.presupuesto-tokens=1000", "tiza.contexto.mensajes-recientes=2"})
class TokensYContextoTests {
    @Autowired
    MockMvc mvc;
    @Autowired
    RepositorioUsuarios usuarios;
    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean(answers = org.mockito.Answers.CALLS_REAL_METHODS)
    ClienteIA clienteIa;

    @BeforeEach
    void preparar() {
        doReturn("Respuesta de prueba").when(clienteIa).consultar(anyList());
    }

    private OidcLoginRequestPostProcessor nuevoAdmin() {
        String sub = subNuevo();
        usuarios.save(new Usuario(sub, "Administradora Tokens", "tk-" + sub.substring(sub.length() - 8) + "@ejemplo.invalid", Rol.ADMIN));
        return sesion(sub);
    }

    private long crearPlan(OidcLoginRequestPostProcessor admin, long limiteTokens) throws Exception {
        String cuerpo = mvc.perform(post("/api/admin/planes").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"nombre\":\"Plan-%s\",\"descripcion\":\"Prueba\",\"precio\":1000,\"moneda\":\"COP\","
                                + "\"periodicidad\":\"MENSUAL\",\"limiteConsultas\":500,\"limiteTokens\":%d,\"beneficios\":[\"Uno\"]}")
                                .formatted(UUID.randomUUID().toString().substring(0, 8), limiteTokens)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.limiteTokens").value(limiteTokens))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(cuerpo, "$.id")).longValue();
    }

    private UUID usuarioConCupo(OidcLoginRequestPostProcessor admin, OidcLoginRequestPostProcessor yo, String sub, long limiteTokens)
            throws Exception {
        mvc.perform(get("/api/yo").with(yo)).andExpect(status().isOk());
        UUID id = usuarios.findBySub(sub).orElseThrow().id();
        long plan = crearPlan(admin, limiteTokens);
        mvc.perform(post("/api/admin/suscripciones").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioId\":\"%s\",\"planId\":%d}".formatted(id, plan))).andExpect(status().isCreated());
        return id;
    }

    private String nueva(OidcLoginRequestPostProcessor yo, String texto, int estado) throws Exception {
        String cuerpo = mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json(texto))).andExpect(status().is(estado)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return estado == 201 ? JsonPath.read(cuerpo, "$.idConversacion") : null;
    }

    private void enviar(OidcLoginRequestPostProcessor yo, String id, String texto) throws Exception {
        mvc.perform(post("/api/conversaciones/" + id + "/mensajes").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json(texto))).andExpect(status().isCreated());
    }

    private void respondeConUso(long entrada, long salida) {
        doReturn(new RespuestaIa("Respuesta con métricas", entrada, salida, "modelo-de-prueba")).when(clienteIa)
                .consultarConUso(anyList(), anyString());
    }

    @Test
    @DisplayName("Se descuentan las métricas reales del proveedor y el usuario ve consumo, saldo, porcentaje y renovación")
    void descuentaLasMetricasReales() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 2000);
        respondeConUso(300, 200);

        nueva(yo, "¿Qué debo revisar del manual de convivencia?", 201);

        mvc.perform(get("/api/consumo").with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.limite").value(2000)).andExpect(jsonPath("$.consumido").value(500))
                .andExpect(jsonPath("$.entrada").value(300)).andExpect(jsonPath("$.salida").value(200))
                .andExpect(jsonPath("$.disponible").value(1500)).andExpect(jsonPath("$.porcentaje").value(25))
                .andExpect(jsonPath("$.nivelAviso").value(0)).andExpect(jsonPath("$.agotado").value(false))
                .andExpect(jsonPath("$.renovacion").isNotEmpty());
        mvc.perform(get("/api/consumo/movimientos").with(yo)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("CONSUMO")).andExpect(jsonPath("$[0].estimado").value(false))
                .andExpect(jsonPath("$[0].total").value(500)).andExpect(jsonPath("$[0].modelo").value("modelo-de-prueba"));
    }

    @Test
    @DisplayName("Sin métricas del proveedor el consumo se estima y el movimiento queda marcado como estimado")
    void estimaCuandoNoHayMetricas() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 50_000);

        nueva(yo, "Consulta sin métricas del proveedor", 201);

        mvc.perform(get("/api/consumo/movimientos").with(yo)).andExpect(jsonPath("$[0].estimado").value(true))
                .andExpect(jsonPath("$[0].entrada").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    @DisplayName("Una consulta que falla no consume cupo ni deja tokens apartados")
    void unaConsultaFallidaNoConsume() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 2000);
        doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada")).when(clienteIa).consultar(anyList());

        nueva(yo, "Consulta que falla", 502);

        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.consumido").value(0))
                .andExpect(jsonPath("$.disponible").value(2000));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_tokens WHERE tipo = 'RESERVA' AND usuario_id = ?", Integer.class, usuarios.findBySub(sub).orElseThrow().id())).isZero();
    }

    @Test
    @DisplayName("Avisos al 80 %, 95 % y 100 %; agotado el cupo se bloquean las consultas nuevas pero el historial sigue disponible")
    void avisosYBloqueoAlAgotarse() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 1000);

        respondeConUso(400, 400);
        String primera = nueva(yo, "Primera consulta", 201);
        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.nivelAviso").value(80)).andExpect(jsonPath("$.porcentaje").value(80));

        respondeConUso(80, 70);
        enviar(yo, primera, "Segunda consulta");
        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.nivelAviso").value(95)).andExpect(jsonPath("$.consumido").value(950));

        respondeConUso(30, 30);
        enviar(yo, primera, "Tercera consulta");
        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.nivelAviso").value(100)).andExpect(jsonPath("$.agotado").value(true))
                .andExpect(jsonPath("$.disponible").value(0));

        mvc.perform(post("/api/conversaciones/" + primera + "/mensajes").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("Cuarta consulta"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.codigo").value("TOKENS_AGOTADOS")).andExpect(content().string(containsString("historial")));
        nueva(yo, "Otra conversación", 403);

        mvc.perform(get("/api/conversaciones").with(yo)).andExpect(status().isOk());
        mvc.perform(get("/api/conversaciones/" + primera).with(yo)).andExpect(status().isOk());
        mvc.perform(get("/api/consumo/movimientos").with(yo)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("El administrador concede tokens adicionales a un usuario y el bloqueo se levanta; un usuario común no puede")
    void tokensAdicionales() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        UUID id = usuarioConCupo(admin, yo, sub, 1000);
        respondeConUso(500, 500);
        nueva(yo, "Agota el cupo", 201);
        nueva(yo, "Ya no hay cupo", 403);

        mvc.perform(post("/api/admin/tokens/usuarios/" + id + "/asignar").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tokens\":5000,\"nota\":\"intento ajeno\"}")).andExpect(status().isForbidden());

        mvc.perform(post("/api/admin/tokens/usuarios/" + id + "/asignar").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokens\":5000,\"nota\":\"Ampliación por caso urgente\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.movimiento.tipo").value("ASIGNACION"))
                .andExpect(jsonPath("$.movimiento.total").value(5000));

        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.limite").value(6000)).andExpect(jsonPath("$.extra").value(5000))
                .andExpect(jsonPath("$.agotado").value(false));
        nueva(yo, "Con tokens adicionales", 201);

        mvc.perform(post("/api/admin/tokens/usuarios/" + id + "/asignar").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tokens\":0}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/tokens/usuarios/" + id + "/asignar").with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tokens\":99999999999}")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Con peticiones simultáneas no se supera el cupo: solo se admite la consulta que cabe")
    void peticionesSimultaneasNoSuperanElCupo() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 1000);
        doAnswer(i -> {
            Thread.sleep(1200);
            return new RespuestaIa("Respuesta lenta", 300L, 300L, "modelo-de-prueba");
        }).when(clienteIa).consultarConUso(anyList(), anyString());

        int hilos = 5;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Integer>> resultados = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            String texto = "Consulta simultánea " + i;
            resultados.add(pool.submit(() -> {
                salida.await();
                return mvc.perform(post("/api/conversaciones").with(yo).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json(texto))).andReturn().getResponse().getStatus();
            }));
        }
        salida.countDown();
        int admitidas = 0;
        for (Future<Integer> f : resultados) {
            if (f.get(30, TimeUnit.SECONDS) == 201) {
                admitidas++;
            }
        }
        pool.shutdown();

        assertThat(admitidas).as("consultas admitidas con el cupo de 1.000 tokens apartado por la primera").isEqualTo(1);
        mvc.perform(get("/api/consumo").with(yo)).andExpect(jsonPath("$.consumido").value(600));
    }

    @Test
    @DisplayName("Una liquidación repetida no cuenta dos veces los mismos tokens")
    void noSeCuentaDosVeces(@Autowired ServicioTokens servicio) {
        UUID usuario = usuarios.save(new Usuario(subNuevo(), "Persona Doble", "doble@ejemplo.invalid", Rol.USUARIO)).id();
        UUID reserva = servicio.reservar(usuario, 5000);
        RespuestaIa respuesta = new RespuestaIa("ok", 100L, 50L, "m");
        UUID conversacion = UUID.randomUUID();

        servicio.liquidar(reserva, usuario, conversacion, respuesta, List.of(), Instrucciones.SISTEMA);
        servicio.liquidar(reserva, usuario, conversacion, respuesta, List.of(), Instrucciones.SISTEMA);

        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(total), 0) FROM movimiento_tokens WHERE usuario_id = ?", Long.class, usuario))
                .isEqualTo(150L);
    }

    @Test
    @DisplayName("La administración ve consumo global e individual, costos estimados e historial; las cifras no incluyen contenido")
    void estadisticasDeAdministracion() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        UUID id = usuarioConCupo(admin, yo, sub, 100_000);
        respondeConUso(1_000_000, 1_000_000);
        nueva(yo, "Texto privado de la consulta del rector", 201);

        mvc.perform(get("/api/admin/tokens/resumen").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.entradaMes").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1_000_000)))
                .andExpect(jsonPath("$.costoMesUsd").isNumber()).andExpect(jsonPath("$.porDia").isArray())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Texto privado"))));
        mvc.perform(get("/api/admin/tokens/usuarios").with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.usuarioId=='" + id + "')].consumido").value(2_000_000));
        mvc.perform(get("/api/admin/tokens/usuarios/" + id).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.uso.limitePlan").value(100_000)).andExpect(jsonPath("$.movimientos[0].tipo").value("CONSUMO"));
        mvc.perform(get("/api/admin/tokens/movimientos").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Texto privado"))));
    }

    @Test
    @DisplayName("Los endpoints de tokens de la administración rechazan a quien no es administrador")
    void soloAdministradores() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        for (String ruta : List.of("/api/admin/tokens/resumen", "/api/admin/tokens/usuarios", "/api/admin/tokens/movimientos")) {
            mvc.perform(get(ruta).with(yo)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/consumo")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Las páginas de consumo se sirven: el usuario ve su cupo y solo la administración abre /admin/tokens")
    void paginasDeConsumo() throws Exception {
        OidcLoginRequestPostProcessor admin = nuevoAdmin();
        String sub = subNuevo();
        OidcLoginRequestPostProcessor yo = sesion(sub);
        usuarioConCupo(admin, yo, sub, 2000);
        respondeConUso(900, 700);
        nueva(yo, "Consulta que consume el 80 por ciento", 201);

        mvc.perform(get("/app/ajustes/suscripcion").with(yo)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tu consumo de tokens")))
                .andExpect(content().string(containsString("1.600")))
                .andExpect(content().string(containsString("Ya usaste el 80")));
        mvc.perform(get("/admin/tokens").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tokens y consumo")));
        mvc.perform(get("/admin/tokens").with(yo)).andExpect(status().isForbidden());
        mvc.perform(get("/planes")).andExpect(status().isOk()).andExpect(content().string(containsString("</span> tokens por <span")));
    }

    private static String largo(String inicio) {
        return inicio + " " + "detalle jurídico del caso ".repeat(18);
    }

    @Test
    @DisplayName("Al acercarse al límite se resumen los mensajes antiguos; el historial original queda completo y el resumen se contabiliza")
    void resumeElContextoAntiguoSinPerderElHistorial() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        doReturn(largo("Respuesta del asistente")).when(clienteIa).consultar(anyList());
        doReturn(new RespuestaIa("RESUMEN: hechos, normas y documentos conservados", 400L, 60L, "modelo-de-prueba")).when(clienteIa)
                .consultarConUso(anyList(), org.mockito.ArgumentMatchers.eq(Instrucciones.RESUMEN));
        String id = nueva(yo, largo("Mensaje 1"), 201);
        for (int i = 2; i <= 4; i++) {
            enviar(yo, id, largo("Mensaje " + i));
        }

        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(jsonPath("$.mensajes.length()").value(8));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensaje WHERE conversacion_id = ?", Integer.class, UUID.fromString(id)))
                .isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT resumen_hasta FROM conversacion WHERE id = ?", Long.class, UUID.fromString(id)))
                .isGreaterThan(0L);
        assertThat(jdbc.queryForObject("SELECT resumen FROM conversacion WHERE id = ?", String.class, UUID.fromString(id)))
                .contains("RESUMEN");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimiento_tokens "
                + "WHERE tipo = 'RESUMEN' AND conversacion_id = ?", Integer.class, UUID.fromString(id))).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("Si el resumen falla, se recorta el contexto antiguo en lugar de superar el límite y la consulta responde")
    void sinResumenSeRecortaElContexto() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        doReturn(largo("Respuesta del asistente")).when(clienteIa).consultar(anyList());
        doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "resumen caído")).when(clienteIa)
                .consultarConUso(anyList(), org.mockito.ArgumentMatchers.eq(Instrucciones.RESUMEN));
        String id = nueva(yo, largo("Mensaje 1"), 201);
        for (int i = 2; i <= 5; i++) {
            enviar(yo, id, largo("Mensaje " + i));
        }

        mvc.perform(get("/api/conversaciones/" + id).with(yo)).andExpect(jsonPath("$.mensajes.length()").value(10));
        assertThat(jdbc.queryForObject("SELECT resumen_hasta FROM conversacion WHERE id = ?", Long.class, UUID.fromString(id)))
                .isZero();
    }

    @Test
    @DisplayName("El resumen de una conversación solo contiene mensajes de esa conversación (aislamiento)")
    void elResumenNoMezclaConversaciones() throws Exception {
        OidcLoginRequestPostProcessor yo = sesion(subNuevo());
        OidcLoginRequestPostProcessor otra = sesion(subNuevo());
        nueva(otra, "Secreto absolutamente ajeno de otra usuaria", 201);
        doReturn(largo("Respuesta del asistente")).when(clienteIa).consultar(anyList());
        doAnswer(i -> {
            List<Turno> turnos = i.getArgument(0);
            assertThat(turnos).extracting(Turno::texto).noneMatch(t -> t.contains("Secreto absolutamente ajeno"));
            return new RespuestaIa("Resumen limpio", 100L, 20L, "m");
        }).when(clienteIa).consultarConUso(anyList(), org.mockito.ArgumentMatchers.eq(Instrucciones.RESUMEN));
        String id = nueva(yo, largo("Mensaje 1"), 201);
        for (int i = 2; i <= 4; i++) {
            enviar(yo, id, largo("Mensaje " + i));
        }
    }
}
