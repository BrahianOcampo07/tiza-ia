package com.tizaia.web;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component("etiquetas")
public class Etiquetas {
    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", COLOMBIA).withZone(ZoneId.of("America/Bogota"));

    public String estado(Object codigo) {
        if (codigo == null) {
            return "Sin plan";
        }
        String texto = codigo.toString().toLowerCase(COLOMBIA);
        return Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }

    public String clase(Object codigo) {
        if (codigo == null) {
            return "etiqueta-neutra";
        }
        return switch (codigo.toString()) {
            case "ACTIVA", "EXITO" -> "etiqueta-ok";
            case "PENDIENTE" -> "etiqueta-alerta";
            case "SUSPENDIDA", "VENCIDA", "DENEGADO" -> "etiqueta-error";
            default -> "etiqueta-neutra";
        };
    }

    public String rol(Object rol) {
        return rol != null && "ADMIN".equals(rol.toString()) ? "Administrador" : "Usuario";
    }

    public String precio(BigDecimal precio, String moneda) {
        if (precio == null || precio.signum() == 0) {
            return "Gratis";
        }
        if ("USD".equals(moneda)) {
            NumberFormat f = NumberFormat.getNumberInstance(COLOMBIA);
            f.setMinimumFractionDigits(2);
            f.setMaximumFractionDigits(2);
            return "US$ " + f.format(precio);
        }
        NumberFormat f = NumberFormat.getIntegerInstance(COLOMBIA);
        return "$" + f.format(precio);
    }

    public String periodo(BigDecimal precio, String moneda, Object periodicidad) {
        if (precio == null || precio.signum() == 0) {
            return "";
        }
        String unidad = periodicidad != null && "ANUAL".equals(periodicidad.toString()) ? "año" : "mes";
        return moneda + " / " + unidad;
    }

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", COLOMBIA).withZone(ZoneId.of("America/Bogota"));

    public String fechaHora(Instant instante) {
        return instante == null ? "—" : FECHA_HORA.format(instante);
    }

    public String fecha(Instant instante) {
        return instante == null ? "—" : FECHA.format(instante);
    }

    public String iso(Instant instante) {
        return instante == null ? "" : instante.toString();
    }
}
