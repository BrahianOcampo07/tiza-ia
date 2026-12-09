package com.tizaia.administracion;

import com.tizaia.api.Pagina;
import com.tizaia.auditoria.Contratos.EntradaAuditoria;
import com.tizaia.auditoria.ServicioAuditoria;
import com.tizaia.cuentas.ServicioUsuarios;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta de la auditoría (solo lectura). Cada petición comprueba el rol ADMIN contra la base de datos. */
@RestController
@RequestMapping("/api/admin/auditoria")
public class ControladorAuditoriaAdmin {
    private final ServicioUsuarios cuentas;
    private final ServicioAuditoria auditoria;

    public ControladorAuditoriaAdmin(ServicioUsuarios cuentas, ServicioAuditoria auditoria) {
        this.cuentas = cuentas;
        this.auditoria = auditoria;
    }

    @GetMapping
    public Pagina<EntradaAuditoria> listar(@AuthenticationPrincipal OidcUser principal,
            @RequestParam(required = false) String q, @RequestParam(required = false) String accion,
            @RequestParam(required = false) String resultado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String orden, @RequestParam(required = false) String dir,
            @RequestParam(required = false) Integer pagina, @RequestParam(required = false) Integer tamano) {
        cuentas.administrador(principal);
        return auditoria.listar(q, accion, resultado, desde, hasta, orden, dir, pagina, tamano);
    }
}
