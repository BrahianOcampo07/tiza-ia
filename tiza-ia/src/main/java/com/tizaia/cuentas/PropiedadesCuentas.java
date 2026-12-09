package com.tizaia.cuentas;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("tiza.admin")
public record PropiedadesCuentas(List<String> correos,
        @DefaultValue("https://tiza.ia/roles") String claimRoles,
        @DefaultValue("administrador") String rolAdministrador) {
    public PropiedadesCuentas {
        correos = correos == null ? List.of() : correos.stream().map(c -> c.strip().toLowerCase()).filter(c -> !c.isEmpty()).toList();
        claimRoles = claimRoles == null || claimRoles.isBlank() ? "https://tiza.ia/roles" : claimRoles.strip();
        rolAdministrador = rolAdministrador == null || rolAdministrador.isBlank() ? "administrador" : rolAdministrador.strip();
    }

    boolean esAdministrador(String correo) {
        return correo != null && correos.contains(correo.strip().toLowerCase());
    }
}
