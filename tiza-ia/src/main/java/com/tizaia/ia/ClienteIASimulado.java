package com.tizaia.ia;

import java.util.List;
import java.util.function.Consumer;

public class ClienteIASimulado implements ClienteIA {
    public static final String ORDEN_ERROR = "/error";
    public static final String ORDEN_TIEMPO = "/tiempo";
    public static final String ORDEN_LENTO = "/lento";

    private static final long PAUSA_FRAGMENTO_MS = 30;
    private static final String AVISO = "[Respuesta simulada de ejemplo; no es orientación jurídica]";

    @Override
    public String consultar(List<Turno> turnos) {
        String consulta = turnos.get(turnos.size() - 1).texto();
        if (consulta.contains(ORDEN_ERROR)) {
            throw new ErrorIa(ErrorIa.Tipo.NO_DISPONIBLE, "Fallo simulado del proveedor");
        }
        if (consulta.contains(ORDEN_TIEMPO)) {
            throw new ErrorIa(ErrorIa.Tipo.TIEMPO_AGOTADO, "Tiempo agotado simulado");
        }
        if (consulta.contains(ORDEN_LENTO)) {
            pausar(3000);
        }
        String cita = consulta.strip().replaceAll("\\s+", " ");
        if (cita.length() > 80) {
            cita = cita.substring(0, 80) + "…";
        }
        return AVISO + "\n\nRecibimos tu consulta: «" + cita + "» (mensajes en este caso: " + turnos.size() + ").\n\n"
                + "En una versión real, aquí aparecería una orientación general con:\n"
                + "- Los puntos que conviene revisar en la normativa aplicable.\n"
                + "- Los pasos sugeridos y los documentos que dejar por escrito.\n"
                + "- Una invitación a verificar las normas citadas con un abogado.";
    }

    @Override
    public RespuestaIa consultarEnFlujo(List<Turno> turnos, String instruccionSistema, Consumer<String> alFragmento) {
        String texto = consultar(turnos);
        if (instruccionSistema.contains(Instrucciones.MARCA_DOCUMENTO)) {
            texto = AVISO + "\n\n## Borrador de ejemplo\n\n**CONSIDERANDO** que [HECHOS DEL CASO].\n\n"
                    + "**RESUELVE**\n\n1. [DECISIÓN].\n2. Comunicar a [DESTINATARIO].\n\n[FIRMA]";
        }
        String[] piezas = texto.split("(?<=\\s)");
        StringBuilder bloque = new StringBuilder();
        try {
            for (int i = 0; i < piezas.length; i++) {
                bloque.append(piezas[i]);
                if ((i + 1) % 3 == 0 || i == piezas.length - 1) {
                    alFragmento.accept(bloque.toString());
                    bloque.setLength(0);
                    pausar(PAUSA_FRAGMENTO_MS);
                }
            }
        } catch (Cancelacion c) {
          // se devuelve lo entregado hasta ahora
        }
        return RespuestaIa.sinMetricas(texto);
    }

    private static void pausar(long milisegundos) {
        try {
            Thread.sleep(milisegundos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
