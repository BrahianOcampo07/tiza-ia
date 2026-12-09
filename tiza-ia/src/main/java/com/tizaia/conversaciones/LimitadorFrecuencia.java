package com.tizaia.conversaciones;

import com.tizaia.api.ExcepcionApi;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Ventana deslizante de un minuto por usuario: limita las consultas a la IA para controlar el costo
 * (RNF-07). Es en memoria: sirve para una sola instancia de la aplicación, que es el alcance actual.
 */
@Component
public class LimitadorFrecuencia {
    private static final long VENTANA_MILISEGUNDOS = 60_000;

    private final Map<UUID, Deque<Long>> intentos = new ConcurrentHashMap<>();
    private final int maximo;
    private final LongSupplier reloj;

    @Autowired
    public LimitadorFrecuencia(PropiedadesConversaciones propiedades) {
        this(propiedades.consultasPorMinuto(), System::currentTimeMillis);
    }

    LimitadorFrecuencia(int maximo, LongSupplier reloj) {
        this.maximo = maximo;
        this.reloj = reloj;
    }

    public void exigirDisponible(UUID usuarioId) {
        long ahora = reloj.getAsLong();
        Deque<Long> cola = intentos.computeIfAbsent(usuarioId, k -> new ArrayDeque<>());
        synchronized (cola) {
            while (!cola.isEmpty() && ahora - cola.peekFirst() >= VENTANA_MILISEGUNDOS) {
                cola.pollFirst();
            }
            if (cola.size() >= maximo) {
                throw new ExcepcionApi(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADAS_CONSULTAS",
                        "Enviaste muchas consultas seguidas. Espera un momento e intenta de nuevo.");
            }
            cola.addLast(ahora);
        }
    }
}
