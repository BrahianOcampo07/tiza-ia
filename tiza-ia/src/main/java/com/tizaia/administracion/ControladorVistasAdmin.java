package com.tizaia.administracion;

import com.tizaia.api.ExcepcionApi;
import com.tizaia.api.Pagina;
import com.tizaia.auditoria.AccionAuditoria;
import com.tizaia.auditoria.ServicioAuditoria;
import com.tizaia.cuentas.ServicioUsuarios;
import com.tizaia.web.NavegacionTabla;
import com.tizaia.suscripciones.ServicioPlanes;
import com.tizaia.suscripciones.ServicioSuscripciones;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
@org.springframework.web.bind.annotation.RequestMapping("/admin")
public class ControladorVistasAdmin {
    private final ServicioUsuarios cuentas;
    private final ServicioAdministracion administracion;
    private final ServicioPlanes planes;
    private final ServicioSuscripciones suscripciones;
    private final ServicioAuditoria auditoria;

    public ControladorVistasAdmin(ServicioUsuarios cuentas, ServicioAdministracion administracion, ServicioPlanes planes,
                                  ServicioSuscripciones suscripciones, ServicioAuditoria auditoria) {
        this.cuentas = cuentas;
        this.administracion = administracion;
        this.planes = planes;
        this.suscripciones = suscripciones;
        this.auditoria = auditoria;
    }

    /** Parámetros vigentes de una tabla (solo los que tienen valor), para armar los enlaces de ordenar y paginar. */
    private static Map<String, String> parametros(Pagina<?> pagina, Object... pares) {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            if (pares[i + 1] != null && !pares[i + 1].toString().isBlank()) {
                mapa.put(pares[i].toString(), pares[i + 1].toString());
            }
        }
        mapa.put("orden", pagina.orden());
        mapa.put("dir", pagina.direccion());
        mapa.put("tamano", String.valueOf(pagina.tamano()));
        return mapa;
    }

    private static LocalDate fecha(String texto) {
        try {
            return texto == null || texto.isBlank() ? null : LocalDate.parse(texto.strip());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private void exigirAdmin(OidcUser principal) {
        try {
            cuentas.administrador(principal);
        } catch (ExcepcionApi e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    @GetMapping
    public String panel(@AuthenticationPrincipal OidcUser principal, Model modelo) {
        exigirAdmin(principal);
        modelo.addAttribute("indicadores", administracion.indicadores());
        modelo.addAttribute("seccion", "panel");
        return "admin/panel";
    }

    @GetMapping("/usuarios")
    public String usuarios(@AuthenticationPrincipal OidcUser principal, Model modelo,
            @RequestParam(required = false) String q, @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long planId, @RequestParam(required = false) String orden,
            @RequestParam(required = false) String dir, @RequestParam(required = false) Integer pagina,
            @RequestParam(required = false) Integer tamano) {
        exigirAdmin(principal);
        Pagina<?> pag = administracion.listarPagina(q, estado, planId, orden, dir, pagina, tamano);
        modelo.addAttribute("pag", pag);
        modelo.addAttribute("tabla", new NavegacionTabla("/admin/usuarios", parametros(pag, "q", q, "estado", estado, "planId", planId), pag));
        modelo.addAttribute("planes", planes.listar());
        modelo.addAttribute("q", q);
        modelo.addAttribute("estado", estado);
        modelo.addAttribute("planId", planId);
        modelo.addAttribute("seccion", "usuarios");
        return "admin/usuarios";
    }

    @GetMapping("/usuarios/{id}")
    public String usuario(@AuthenticationPrincipal OidcUser principal, @PathVariable UUID id, Model modelo) {
        exigirAdmin(principal);
        try {
            modelo.addAttribute("detalle", administracion.detalle(id));
        } catch (ExcepcionApi e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        modelo.addAttribute("planesActivos", planes.activos());
        modelo.addAttribute("seccion", "usuarios");
        return "admin/usuario";
    }

    @GetMapping("/tokens")
    public String tokens(@AuthenticationPrincipal OidcUser principal, Model modelo) {
        exigirAdmin(principal);
        modelo.addAttribute("seccion", "tokens");
        return "admin/tokens";
    }

    @GetMapping("/suscripciones")
    public String suscripciones(@AuthenticationPrincipal OidcUser principal, Model modelo,
            @RequestParam(defaultValue = "suscripciones") String pestana, @RequestParam(required = false) String q,
            @RequestParam(required = false) String estado, @RequestParam(required = false) Long planId,
            @RequestParam(required = false) String orden, @RequestParam(required = false) String dir,
            @RequestParam(required = false) Integer pagina, @RequestParam(required = false) Integer tamano) {
        exigirAdmin(principal);
        boolean enPlanes = "planes".equals(pestana);
        modelo.addAttribute("pestana", enPlanes ? "planes" : "suscripciones");
        modelo.addAttribute("planes", planes.listar());
        if (enPlanes) {
            modelo.addAttribute("pag", null);
        } else {
            Pagina<?> pag = administracion.suscripcionesPagina(q, estado, planId, orden, dir, pagina, tamano);
            modelo.addAttribute("pag", pag);
            modelo.addAttribute("tabla", new NavegacionTabla("/admin/suscripciones", parametros(pag, "q", q, "estado", estado, "planId", planId), pag));
            modelo.addAttribute("personas", administracion.listar(null, "ACTIVA", null));
        }
        modelo.addAttribute("q", q);
        modelo.addAttribute("estado", estado);
        modelo.addAttribute("planId", planId);
        modelo.addAttribute("seccion", "suscripciones");
        return "admin/suscripciones";
    }

    @GetMapping("/auditoria")
    public String auditoria(@AuthenticationPrincipal OidcUser principal, Model modelo,
            @RequestParam(required = false) String q, @RequestParam(required = false) String accion,
            @RequestParam(required = false) String resultado, @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta, @RequestParam(required = false) String orden,
            @RequestParam(required = false) String dir, @RequestParam(required = false) Integer pagina,
            @RequestParam(required = false) Integer tamano) {
        exigirAdmin(principal);
        LocalDate fechaDesde = fecha(desde);
        LocalDate fechaHasta = fecha(hasta);
        Pagina<?> pag;
        try {
            pag = this.auditoria.listar(q, accion, resultado, fechaDesde, fechaHasta, orden, dir, pagina, tamano);
        } catch (ExcepcionApi e) {
            // Filtro con un valor inexistente (enlace manipulado): se muestra la lista sin ese filtro.
            accion = null;
            resultado = null;
            pag = this.auditoria.listar(q, null, null, fechaDesde, fechaHasta, orden, dir, pagina, tamano);
        }
        modelo.addAttribute("pag", pag);
        modelo.addAttribute("tabla", new NavegacionTabla("/admin/auditoria", parametros(pag, "q", q, "accion", accion, "resultado", resultado,
                "desde", fechaDesde, "hasta", fechaHasta), pag));
        modelo.addAttribute("acciones", AccionAuditoria.values());
        modelo.addAttribute("q", q);
        modelo.addAttribute("accion", accion);
        modelo.addAttribute("resultado", resultado);
        modelo.addAttribute("desde", fechaDesde);
        modelo.addAttribute("hasta", fechaHasta);
        modelo.addAttribute("seccion", "auditoria");
        return "admin/auditoria";
    }
}
