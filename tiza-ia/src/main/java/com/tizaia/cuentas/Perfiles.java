package com.tizaia.cuentas;

import java.util.UUID;

public final class Perfiles {
    private Perfiles() {
    }

    public record Perfil(UUID id, String nombre, String correo, String institucion, Rol rol, boolean perfilCompleto) {
        static Perfil de(Usuario u) {
            return new Perfil(u.id(), u.nombre(), u.correo(), u.institucion(), u.rol(), u.perfilCompleto());
        }
    }

    public record SolicitudPerfil(String nombre, String institucion) {
    }
}
