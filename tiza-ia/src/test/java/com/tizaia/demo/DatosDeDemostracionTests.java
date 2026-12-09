package com.tizaia.demo;

import static com.tizaia.AyudaPruebas.json;
import static com.tizaia.AyudaPruebas.sesion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tizaia.cuentas.EstadoCuenta;
import com.tizaia.cuentas.RepositorioUsuarios;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

class DatosDeDemostracionTests {
    @SpringBootTest
    @AutoConfigureMockMvc
    @DisplayName("Por defecto no se cargan")
    static class Apagado {
        @Autowired
        ApplicationContext contexto;

        @Test
        void noExiste() {
            assertThat(contexto.getBeanNamesForType(DatosDeDemostracion.class)).isEmpty();
        }
    }

    @SpringBootTest(properties = {"tiza.demo.activo=true", "spring.datasource.url=jdbc:h2:mem:demo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"})
    @AutoConfigureMockMvc
    @DisplayName("Con TIZA_DEMO=true")
    static class Encendido {
        @Autowired
        MockMvc mvc;
        @Autowired
        RepositorioUsuarios usuarios;
        @Autowired
        DatosDeDemostracion demostracion;

        private Usuario cuenta(String correo) {
            return usuarios.findBySub("pruebas|" + correo).orElseThrow();
        }

        @Test
        @DisplayName("quedan las cuentas demo identificadas, con los planes y estados esperados")
        void cuentasDemo() throws Exception {
            assertThat(cuenta(DatosDeDemostracion.ADMIN).rol()).isEqualTo(Rol.ADMIN);
            assertThat(cuenta(DatosDeDemostracion.ADMIN).nombre()).startsWith("Demo ·");
            assertThat(cuenta(DatosDeDemostracion.SUSPENDIDO).estado()).isEqualTo(EstadoCuenta.SUSPENDIDA);

            mvc.perform(get("/api/suscripcion").with(sesion("pruebas|" + DatosDeDemostracion.GRATUITO)))
                    .andExpect(jsonPath("$.plan.nombre").value("Gratuito")).andExpect(jsonPath("$.planSolicitado.nombre").value("Avanzado"));
            mvc.perform(get("/api/suscripcion").with(sesion("pruebas|" + DatosDeDemostracion.ACTIVO)))
                    .andExpect(jsonPath("$.plan.nombre").value("Básico")).andExpect(jsonPath("$.estado").value("ACTIVA"))
                    .andExpect(jsonPath("$.usadas").value(2));
            mvc.perform(get("/api/suscripcion").with(sesion("pruebas|" + DatosDeDemostracion.VENCIDO)))
                    .andExpect(jsonPath("$.estado").value("VENCIDA")).andExpect(jsonPath("$.puedeConsultar").value(false));
            mvc.perform(get("/api/suscripcion").with(sesion("pruebas|" + DatosDeDemostracion.LIMITADO)))
                    .andExpect(jsonPath("$.restantes").value(0)).andExpect(jsonPath("$.puedeConsultar").value(false));
        }

        @Test
        @DisplayName("la cuenta suspendida no puede usar el servicio y la de plan vencido recibe su aviso")
        void restricciones() throws Exception {
            mvc.perform(get("/api/conversaciones").with(sesion("pruebas|" + DatosDeDemostracion.SUSPENDIDO)))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.codigo").value("CUENTA_SUSPENDIDA"));
            mvc.perform(post("/api/conversaciones").with(sesion("pruebas|" + DatosDeDemostracion.VENCIDO)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(json("Hola")))
                    .andExpect(jsonPath("$.error.codigo").value("SUSCRIPCION_VENCIDA"));
            mvc.perform(post("/api/conversaciones").with(sesion("pruebas|" + DatosDeDemostracion.LIMITADO)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(json("Hola")))
                    .andExpect(jsonPath("$.error.codigo").value("LIMITE_ALCANZADO"));
        }

        @Test
        @DisplayName("es reproducible: ejecutarlo otra vez no duplica nada")
        void idempotente() {
            long antes = usuarios.count();
            demostracion.run(null);
            assertThat(usuarios.count()).isEqualTo(antes);
        }
    }
}
