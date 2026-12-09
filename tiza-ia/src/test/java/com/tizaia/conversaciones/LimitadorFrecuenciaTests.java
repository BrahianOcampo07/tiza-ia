package com.tizaia.conversaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tizaia.api.ExcepcionApi;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LimitadorFrecuenciaTests {
    private final AtomicLong reloj = new AtomicLong(1_000_000);
    private final LimitadorFrecuencia limitador = new LimitadorFrecuencia(3, reloj::get);

    @Test
    @DisplayName("CP-36: tras agotar el cupo del minuto se responde 429")
    void agotadoElCupoSeRechaza() {
        UUID usuario = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            limitador.exigirDisponible(usuario);
        }
        assertThatThrownBy(() -> limitador.exigirDisponible(usuario))
                .isInstanceOfSatisfying(ExcepcionApi.class, e -> {
                    assertThat(e.estado()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.codigo()).isEqualTo("DEMASIADAS_CONSULTAS");
                });
    }

    @Test
    @DisplayName("CP-36: el cupo se recupera cuando pasa el minuto")
    void elCupoSeRecuperaConElTiempo() {
        UUID usuario = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            limitador.exigirDisponible(usuario);
        }
        reloj.addAndGet(59_999);
        assertThatThrownBy(() -> limitador.exigirDisponible(usuario)).isInstanceOf(ExcepcionApi.class);
        reloj.addAndGet(1);
        assertThatCode(() -> limitador.exigirDisponible(usuario)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("CP-36: el límite es por usuario: agotar el de uno no afecta a otro")
    void elLimiteEsPorUsuario() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            limitador.exigirDisponible(a);
        }
        assertThatThrownBy(() -> limitador.exigirDisponible(a)).isInstanceOf(ExcepcionApi.class);
        assertThatCode(() -> limitador.exigirDisponible(b)).doesNotThrowAnyException();
    }
}
