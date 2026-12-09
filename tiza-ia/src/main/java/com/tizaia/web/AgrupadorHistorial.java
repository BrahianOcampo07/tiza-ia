package com.tizaia.web;

import com.tizaia.conversaciones.Contratos.ResumenConversacion;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AgrupadorHistorial {
    public record Grupo(String titulo, List<ResumenConversacion> conversaciones) {
    }

    private final Clock reloj;
    private final ZoneId zona;

    @Autowired
    public AgrupadorHistorial(@Value("${tiza.zona-horaria:America/Bogota}") String zona) {
        this(Clock.systemUTC(), ZoneId.of(zona));
    }

    AgrupadorHistorial(Clock reloj, ZoneId zona) {
        this.reloj = reloj;
        this.zona = zona;
    }

    public List<Grupo> agrupar(List<ResumenConversacion> conversaciones) {
        LocalDate hoy = LocalDate.now(reloj.withZone(zona));
        Map<String, List<ResumenConversacion>> grupos = new LinkedHashMap<>();
        for (String titulo : List.of("Hoy", "Ayer", "Últimos 7 días", "Anteriores")) {
            grupos.put(titulo, new ArrayList<>());
        }
        for (ResumenConversacion c : conversaciones) {
            long dias = hoy.toEpochDay() - c.actualizada().atZone(zona).toLocalDate().toEpochDay();
            String titulo = dias <= 0 ? "Hoy" : dias == 1 ? "Ayer" : dias <= 7 ? "Últimos 7 días" : "Anteriores";
            grupos.get(titulo).add(c);
        }
        return grupos.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(e -> new Grupo(e.getKey(), List.copyOf(e.getValue())))
                .toList();
    }
}
