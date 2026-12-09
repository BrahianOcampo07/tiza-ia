package com.tizaia.tokens;

import com.tizaia.ia.Turno;
import java.util.List;

public final class Tokens {
    private Tokens() {
    }

    /** Aproximación para español: unos 3,5 caracteres por token (conservadora: tiende a sobrestimar). */
    public static long estimar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return 0;
        }
        return (long) Math.ceil(texto.length() / 3.5);
    }

    public static long estimar(List<Turno> turnos) {
        return turnos.stream().mapToLong(t -> estimar(t.texto())).sum();
    }
}
