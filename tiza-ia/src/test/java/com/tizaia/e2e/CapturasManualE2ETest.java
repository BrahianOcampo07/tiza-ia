package com.tizaia.e2e;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.ScreenshotType;
import com.tizaia.cuentas.Institucion;
import com.tizaia.cuentas.RepositorioInstituciones;
import com.tizaia.cuentas.Rol;
import com.tizaia.cuentas.Usuario;
import com.tizaia.ia.ErrorIa;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * No es una prueba: recorre la aplicación con datos ficticios y guarda las capturas del manual de usuario.
 * Solo se ejecuta si se pide expresamente:
 * {@code ./mvnw test -Dgroups=e2e -Dgrupos.excluidos=ninguno -Dtest=CapturasManualE2ETest -Dtiza.capturas=<carpeta>}
 */
@EnabledIfSystemProperty(named = "tiza.capturas", matches = ".+")
@TestPropertySource(properties = "tiza.registro.exigir-institucion=true")
class CapturasManualE2ETest extends E2EBase {

    private static final String RESPUESTA = """
            Antes de imponer una sanción conviene asegurar el **debido proceso**. En términos generales:

            1. **Verifique el manual de convivencia:** la falta y la sanción deben estar descritas allí antes de los hechos.
            2. **Comunique los cargos** por escrito al estudiante y a su acudiente.
            3. **Escuche los descargos** y permita aportar y controvertir pruebas.
            4. **Decida de forma motivada** y proporcional a la falta.
            5. **Informe los recursos** disponibles y el plazo para presentarlos.

            ¿Quiere que detallemos alguno de estos pasos para su caso?""";

    private static final String BORRADOR = """
            **RESOLUCIÓN RECTORAL N.º [NÚMERO]**
            [FECHA]

            Por la cual se decide un proceso de convivencia escolar.

            **CONSIDERANDO**

            Que el estudiante [NOMBRE DEL ESTUDIANTE] fue informado de los cargos y presentó sus descargos, y que la conducta está descrita en el manual de convivencia.

            **RESUELVE**

            1. Imponer la medida [MEDIDA PREVISTA EN EL MANUAL], proporcional a la falta.
            2. Informar que proceden los recursos señalados en el manual de convivencia.

            COMUNÍQUESE Y CÚMPLASE.""";

    @Autowired
    private RepositorioInstituciones instituciones;
    @Autowired
    private ServicioSuscripciones suscripciones;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> capturas = new ArrayList<>();
    private Path carpeta;

    private Page nuevaVentana(int ancho, int alto) {
        return nuevaPagina(nuevoContexto(new Browser.NewContextOptions().setViewportSize(ancho, alto)
                .setLocale("es-CO").setTimezoneId("America/Bogota").setDeviceScaleFactor(ancho < 600 ? 2 : 1.25)));
    }

    private String persona(String nombre, String correo, Rol rol) {
        String sub = subNuevo();
        Usuario nuevo = new Usuario(sub, nombre, correo + "@ejemplo.invalid", rol);
        String colegio = "Institución Educativa San José";
        nuevo.actualizarPerfil(nombre, instituciones.findByNombreIgnoreCase(colegio)
                .orElseGet(() -> instituciones.save(new Institucion(colegio))));
        repositorioUsuarios.save(nuevo);
        return sub;
    }

    private void reposo(Page p) {
        p.waitForTimeout(450);
        p.waitForFunction("() => document.getAnimations().every(a => a.effect.getTiming().iterations === Infinity || a.playState !== 'running')");
    }

    /** Guarda la captura y la posición (en %) de los elementos que el manual señala: pares clave, selector. */
    private void capturar(Page p, String id, String... marcas) {
        reposo(p);
        p.mouse().move(0, 0);
        p.screenshot(new Page.ScreenshotOptions().setPath(carpeta.resolve(id + ".jpg")).setType(ScreenshotType.JPEG).setQuality(84));
        double ancho = p.viewportSize().width;
        double alto = p.viewportSize().height;
        List<String> cajas = new ArrayList<>();
        for (int i = 0; i < marcas.length; i += 2) {
            Locator elemento = p.locator(marcas[i + 1]).first();
            BoundingBox c = elemento.count() > 0 && elemento.isVisible() && aLaVista(elemento) ? elemento.boundingBox() : null;
            if (c == null || c.x >= ancho || c.y >= alto || c.x + c.width <= 0 || c.y + c.height <= 0) {
                System.out.println("MARCA-AUSENTE " + id + " " + marcas[i] + " " + marcas[i + 1]);
                continue;
            }
            double x = Math.max(0, c.x);
            double y = Math.max(0, c.y);
            cajas.add(String.format(Locale.ROOT, "{\"clave\":\"%s\",\"x\":%.2f,\"y\":%.2f,\"w\":%.2f,\"h\":%.2f}", marcas[i],
                    x * 100 / ancho, y * 100 / alto, (Math.min(ancho, c.x + c.width) - x) * 100 / ancho,
                    (Math.min(alto, c.y + c.height) - y) * 100 / alto));
        }
        capturas.add(String.format("\"%s\":{\"ancho\":%d,\"alto\":%d,\"marcas\":[%s]}", id, (int) ancho, (int) alto, String.join(",", cajas)));
    }

    /** Falso si el elemento queda tapado o fuera del área desplazable (p. ej. dentro de una ventana emergente). */
    private static boolean aLaVista(Locator elemento) {
        return (Boolean) elemento.evaluate("e => { const r = e.getBoundingClientRect();"
                + " const x = (Math.max(r.left, 0) + Math.min(r.right, innerWidth)) / 2;"
                + " const y = (Math.max(r.top, 0) + Math.min(r.bottom, innerHeight)) / 2;"
                + " const t = document.elementFromPoint(x, y); return !!t && (e.contains(t) || t.contains(e)); }");
    }

    private void consultar(Page p, String texto) {
        p.locator("#texto").fill(texto);
        p.locator("#boton-enviar").click();
        p.waitForURL(Pattern.compile(".*/app/c/.+"));
        p.locator("#lista-mensajes article").last().getByText("debido proceso").waitFor();
    }

    private void pestana(Page p, String nombre) {
        p.locator("#tab-ajustes-" + nombre).click();
    }

    @Test
    @DisplayName("Capturas del manual de usuario")
    void recorrido() throws IOException {
        carpeta = Path.of(System.getProperty("tiza.capturas"));
        Files.createDirectories(carpeta);
        doReturn(RESPUESTA).when(clienteIa).consultar(anyList());

        publicas();
        registro();
        documentos();
        usuario(persona("Marta Ríos", "marta.rios", Rol.USUARIO));
        administrador();

        Files.writeString(carpeta.resolve("capturas.json"), "{" + String.join(",\n", capturas) + "}", StandardCharsets.UTF_8);
    }

    private void publicas() {
        Page p = nuevaVentana(1280, 800);
        p.navigate(base() + "/");
        capturar(p, "portada", "marca", "header a", "titular", "#hero-titulo", "menu", "header nav");
        p.locator("#como-funciona").scrollIntoViewIfNeeded();
        p.evaluate("document.querySelector('#como-funciona').scrollIntoView({block:'start', behavior:'instant'})");
        capturar(p, "portada-como", "pasos", "#como-funciona");
        p.evaluate("document.querySelector('#planes').scrollIntoView({block:'start', behavior:'instant'})");
        capturar(p, "portada-planes", "planes", "#planes");
        p.navigate(base() + "/login");
        capturar(p, "acceso", "pestanas", "main a[href*='registro'] >> xpath=..", "entrar", "a.btn-acceso", "google", "a.btn-google");
        p.navigate(base() + "/login?suspendida");
        capturar(p, "cuenta-suspendida", "aviso", "#aviso-suspendida");
        p.navigate(base() + "/planes");
        capturar(p, "planes", "titulo", "main h1");
        p.navigate(base() + "/terminos");
        capturar(p, "terminos", "titulo", "main h1");
        p.navigate(base() + "/privacidad");
        capturar(p, "privacidad", "titulo", "main h1");
    }

    private void registro() {
        String sub = subNuevo();
        repositorioUsuarios.save(new Usuario(sub, "Elena Marín", "elena.marin@ejemplo.invalid", Rol.USUARIO));
        Page p = nuevaVentana(1280, 800);
        p.navigate(direccionDeSesion(sub, "/app"));
        p.waitForURL(base() + "/app/registro");
        p.locator("#registro-institucion").fill("Institución Educativa San José");
        capturar(p, "registro", "nombre", "#registro-nombre", "institucion", "#registro-institucion",
                "guardar", "#formulario-registro button[type=submit]");
        p.locator("#formulario-registro button[type=submit]").click();
        p.waitForURL(base() + "/app");
    }

    private void documentos() {
        String sub = persona("Gloria Henao", "gloria.henao", Rol.USUARIO);
        Page p = nuevaVentana(1280, 800);
        p.navigate(direccionDeSesion(sub, "/app"));
        p.waitForURL(base() + "/app");
        suscripciones.asignar(repositorioUsuarios.findBySub(sub).orElseThrow().id(),
                jdbc.queryForObject("select id from plan where nombre = 'Avanzado'", Long.class));
        p.reload();
        consultar(p, "Un estudiante incumplió el manual de convivencia. ¿Cómo procedo?");
        p.locator("[data-abrir-documento]").click();
        p.locator("#documento-indicaciones").fill("Incluir los recursos que proceden.");
        capturar(p, "documento-pedir", "tipo", "#documento-tipo", "indicaciones", "#documento-indicaciones",
                "generar", "#formulario-documento button[type=submit]");
        doReturn(BORRADOR).when(clienteIa).consultar(anyList());
        p.locator("#formulario-documento button[type=submit]").click();
        p.locator("article[data-documento] [data-descargar]").waitFor();
        p.locator("article[data-documento] [data-descargar]").scrollIntoViewIfNeeded();
        capturar(p, "documento-borrador", "borrador", "article[data-documento] [data-markdown]",
                "descargar", "article[data-documento] [data-descargar]");
        doReturn(RESPUESTA).when(clienteIa).consultar(anyList());
    }

    private void usuario(String sub) {
        Page p = nuevaVentana(1280, 800);
        p.navigate(direccionDeSesion(sub, "/app"));
        p.waitForURL(base() + "/app");
        capturar(p, "inicio-consulta", "compositor", "#formulario-consulta", "sugerencias", "#panel-sugerencias",
                "modos", ".pestanas-modo", "nueva", "#barra-lateral a[aria-keyshortcuts]", "cuenta", "#boton-cuenta");

        p.locator("#pestana-armar").click();
        capturar(p, "armar", "modos", ".pestanas-modo", "opciones", "#panel-armar", "usar", "#usar-consulta");
        p.locator("#pestana-sugerencias").click();

        p.navigate(base() + "/app/perfil");
        p.locator("#nombre").waitFor();
        p.locator("#nombre").fill("Marta Ríos");
        p.locator("#institucion").fill("Institución Educativa San José");
        p.locator("#boton-guardar").click();
        p.locator("#estado-perfil:has-text('guardados')").waitFor();
        p.navigate(base() + "/app?ajustes=cuenta");
        p.locator("#nombre").waitFor();
        capturar(p, "ajustes-cuenta", "pestanas", "#dialogo-ajustes [role=tablist]", "nombre", "#nombre", "institucion", "#institucion",
                "guardar", "#boton-guardar", "cerrar", "#ajustes-cerrar", "guia", "#dialogo-ajustes .ajustes-guia");

        p.navigate(base() + "/app?ajustes=suscripcion");
        p.locator("#nombre-plan").waitFor();
        capturar(p, "ajustes-suscripcion", "plan", "#nombre-plan", "consultas", "#consultas-usadas", "tokens", "#consumo-tokens");
        p.locator("[data-solicitar]").first().scrollIntoViewIfNeeded();
        capturar(p, "ajustes-planes", "solicitar", "[data-solicitar]");
        pestana(p, "apariencia");
        capturar(p, "ajustes-apariencia", "tema", "[aria-labelledby=rot-tema]", "texto", "[aria-labelledby=rot-texto]", "densidad", "[aria-labelledby=rot-densidad]");
        pestana(p, "preferencias");
        capturar(p, "ajustes-preferencias", "envio", "[aria-labelledby=rot-envio]", "restablecer", "#ajustes-restablecer");
        pestana(p, "suscripcion");
        p.locator("[data-solicitar][aria-label$='Básico']").click();
        p.locator("#solicitud-pendiente").waitFor();
        p.locator("#solicitud-pendiente").scrollIntoViewIfNeeded();
        capturar(p, "solicitud-plan", "pendiente", "#solicitud-pendiente", "cancelar", "#cancelar-solicitud");

        p.navigate(base() + "/app");
        p.locator("#texto").fill("¿Qué debo hacer antes de sancionar a un estudiante?");
        capturar(p, "escribir", "campo", "#texto", "enviar", "#boton-enviar", "privacidad", "#aviso-privacidad", "modos", ".pestanas-modo");
        consultar(p, "¿Qué debo hacer antes de sancionar a un estudiante?");
        capturar(p, "conversacion", "pregunta", "[data-mensaje-usuario]", "respuesta", "#lista-mensajes article", "acciones", "#lista-mensajes article [data-acciones]",
                "seguir", "#formulario-consulta", "documentos", "a[data-abrir-ajustes=suscripcion]:has-text('Generar documentos')", "contexto", "#contexto");
        p.locator("#contexto summary").click();
        capturar(p, "contexto", "uso", "#contexto div > progress", "detalle", "#contexto dl", "nueva", "#contexto a");
        p.locator("#contexto summary").click();

        p.navigate(base() + "/app");
        consultar(p, "¿Qué pasos sigue la contratación de un docente?");
        p.navigate(base() + "/app");
        consultar(p, "¿Cómo debo tratar los datos de las familias?");

        p.locator("#barra-lateral [data-menu-conversacion]").first().click();
        capturar(p, "menu-conversacion", "menu", "#menu-conversacion", "buscar", "#buscar-consultas");
        p.locator("#menu-conversacion [data-accion-menu=renombrar]").click();
        capturar(p, "renombrar", "nombre", "#renombrar-nombre", "guardar", "#renombrar-aceptar");
        p.keyboard().press("Escape");
        p.locator("#barra-lateral [data-menu-conversacion]").first().click();
        p.locator("#menu-conversacion [data-accion-menu=eliminar]").click();
        capturar(p, "eliminar", "aviso", "#confirmar-texto", "aceptar", "#confirmar-aceptar");
        p.keyboard().press("Escape");
        p.locator("#barra-lateral [data-menu-conversacion]").last().click();
        p.locator("#menu-conversacion [data-accion-menu=archivar]").click();
        if (p.locator("#dialogo-confirmar").isVisible()) {
            p.locator("#confirmar-aceptar").click();
        }
        p.locator("#seccion-archivadas").waitFor();
        p.locator("#seccion-archivadas summary, #seccion-archivadas button").first().click();
        capturar(p, "archivadas", "archivadas", "#seccion-archivadas");

        p.waitForTimeout(6000); // deja desaparecer el aviso «Conversación archivada»
        p.locator("#boton-cuenta").click();
        capturar(p, "menu-cuenta", "menu", "#menu-cuenta", "boton", "#boton-cuenta");
        p.keyboard().press("Escape");

        p.locator("#boton-plegar").click();
        capturar(p, "barra-plegada", "plegar", "#boton-plegar");
        p.locator("#boton-plegar").click();

        doThrow(new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "caída simulada")).when(clienteIa).consultar(anyList());
        p.navigate(base() + "/app");
        p.locator("#texto").fill("¿Puedo modificar el calendario académico?");
        p.locator("#boton-enviar").click();
        p.locator("[role=alert]").first().waitFor();
        capturar(p, "error-respuesta", "error", "[role=alert]");
        doReturn(RESPUESTA).when(clienteIa).consultar(anyList());

        p.navigate(base() + "/pagina-que-no-existe");
        capturar(p, "no-encontrada", "titulo", "main h1");

        p.navigate(base() + "/app?ajustes=cuenta");
        pestana(p, "apariencia");
        p.getByLabel("Oscuro").check();
        p.keyboard().press("Escape");
        p.navigate(base() + "/app");
        capturar(p, "tema-oscuro", "compositor", "#formulario-consulta");

        Page movil = nuevaVentana(390, 780);
        movil.navigate(direccionDeSesion(sub, "/app"));
        movil.waitForURL(base() + "/app");
        capturar(movil, "movil-consulta", "menu", "#boton-menu", "compositor", "#formulario-consulta");
        movil.locator("#boton-menu").click();
        movil.locator("#barra-lateral").waitFor();
        capturar(movil, "movil-menu", "historial", "#barra-lateral");
    }

    private void administrador() {
        persona("Carlos Mejía", "carlos.mejia", Rol.USUARIO);
        persona("Luisa Fernanda Gómez", "luisa.gomez", Rol.USUARIO);
        persona("Andrés Patiño", "andres.patino", Rol.USUARIO);
        persona("Diana Salazar", "diana.salazar", Rol.USUARIO);
        persona("Jorge Castaño", "jorge.castano", Rol.USUARIO);
        persona("Paola Quintero", "paola.quintero", Rol.USUARIO);
        persona("Héctor Arias", "hector.arias", Rol.USUARIO);
        persona("Natalia Orozco", "natalia.orozco", Rol.USUARIO);
        persona("Ricardo Vélez", "ricardo.velez", Rol.USUARIO);
        persona("Sandra Londoño", "sandra.londono", Rol.USUARIO);
        persona("Mauricio Duque", "mauricio.duque", Rol.USUARIO);
        Page visitas = nuevaVentana(1280, 800);
        repositorioUsuarios.findAll().stream().filter(u -> u.rol() == Rol.USUARIO).forEach(u -> {
            visitas.navigate(direccionDeSesion(u.sub(), "/app"));
            visitas.waitForURL(base() + "/app");
        });
        String subAdmin = persona("Adriana Torres", "administracion", Rol.ADMIN);

        Page p = nuevaVentana(1280, 800);
        p.navigate(direccionDeSesion(subAdmin, "/admin"));
        p.waitForURL(base() + "/admin");

        p.navigate(base() + "/admin/suscripciones?estado=PENDIENTE");
        capturar(p, "admin-solicitudes", "filtros", "form[role=search]", "activar", "[data-accion=activar-suscripcion]",
                "rechazar", "[data-accion=cancelar-suscripcion]");
        p.locator("[data-accion=activar-suscripcion]").first().click();
        p.locator("#confirmar-aceptar").click();
        p.locator("#tabla-suscripciones:has-text('No hay suscripciones')").waitFor();

        p.navigate(base() + "/admin/usuarios?q=jorge");
        p.getByText("Gestionar").first().click();
        p.locator("[data-accion=suspender]").click();
        capturar(p, "admin-confirmar", "texto", "#confirmar-texto", "aceptar", "#confirmar-aceptar");
        p.locator("#confirmar-aceptar").click();
        p.locator("#estado-cuenta:has-text('Suspendida')").waitFor();
        capturar(p, "admin-detalle", "estado", "#estado-cuenta", "datos", "#formulario-edicion", "suscripcion", "#formulario-asignar");

        p.evaluate("document.querySelector('[data-accion=reactivar]').scrollIntoView({block:'center', behavior:'instant'})");
        capturar(p, "admin-acceso", "reactivar", "[data-accion=reactivar]", "eliminar", "[data-accion=eliminar]");

        p.navigate(base() + "/admin/tokens");
        p.locator("#kpi-costo-mes:not(:has-text('—'))").waitFor();
        p.locator("#buscar-usuario").fill("Marta");
        p.locator("#cuerpo-usuarios button:not([disabled])").first().waitFor();
        p.waitForTimeout(500);
        p.locator("#cuerpo-usuarios button:not([disabled])").first().click();
        p.locator("#tokens-cantidad").fill("50000");
        p.locator("#tokens-nota").fill("Refuerzo por periodo de matrículas");
        capturar(p, "admin-conceder", "cantidad", "#tokens-cantidad", "motivo", "#tokens-nota");
        p.locator("#formulario-tokens button[type=submit]").click();
        p.locator("#estado-accion:has-text('concedieron')").waitFor();
        p.navigate(base() + "/admin/tokens");
        p.locator("#kpi-costo-mes:not(:has-text('—'))").waitFor();
        capturar(p, "admin-tokens", "indicadores", "#kpi-entrada", "costo", "#kpi-costo-mes", "grafica", "#grafica-dias");
        p.evaluate("document.querySelector('#titulo-usuarios').scrollIntoView({block:'start', behavior:'instant'})");
        capturar(p, "admin-cupos", "buscar", "#buscar-usuario", "orden", "th[data-orden=consumido]", "tabla", "#cuerpo-usuarios", "paginas", "nav.paginacion");

        p.navigate(base() + "/admin");
        capturar(p, "admin-panel", "menu", "#barra-lateral nav", "usuarios", "#kpi-usuarios", "pendientes", "#kpi-pendientes",
                "recientes", "#titulo-recientes", "plan", "#titulo-por-plan");
        p.setViewportSize(1280, 960);
        p.navigate(base() + "/admin/usuarios?orden=nombre&dir=asc");
        capturar(p, "admin-usuarios", "filtros", "form[role=search]", "orden", "#tabla-usuarios th[aria-sort=ascending]",
                "gestionar", "#tabla-usuarios tbody a", "paginas", "nav.paginacion");
        p.setViewportSize(1280, 800);
        p.navigate(base() + "/admin/suscripciones");
        capturar(p, "admin-suscripciones", "asignar", "#formulario-asignar-global", "tabla", "#tabla-suscripciones");
        p.navigate(base() + "/admin/suscripciones?pestana=planes");
        capturar(p, "admin-planes", "nuevo", "#boton-nuevo-plan", "lista", "#lista-planes", "editar", "[data-accion=editar-plan]");
        p.setViewportSize(1280, 1060);
        p.locator("#boton-nuevo-plan").click();
        capturar(p, "admin-nuevo-plan", "formulario", "#formulario-plan",
                "documentos", "#formulario-plan label:has([name=generaDocumentos])");
        p.keyboard().press("Escape");
        p.setViewportSize(1280, 800);
        p.navigate(base() + "/admin/auditoria");
        capturar(p, "admin-auditoria", "filtros", "form[role=search]", "tabla", "#tabla-auditoria", "paginas", "nav.paginacion");

        Page movil = nuevaVentana(390, 780);
        movil.navigate(direccionDeSesion(subAdmin, "/admin"));
        movil.waitForURL(base() + "/admin");
        capturar(movil, "admin-movil", "menu", "#boton-menu");
    }
}
