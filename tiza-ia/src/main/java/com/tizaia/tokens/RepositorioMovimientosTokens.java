package com.tizaia.tokens;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Libro de tokens. Las sumas se calculan en la base de datos con JPQL parametrizado (nunca se concatena texto):
 * es, junto con el recifrado, una excepción documentada a la regla «solo consultas derivadas».
 */
public interface RepositorioMovimientosTokens extends JpaRepository<MovimientoTokens, UUID> {
    interface SumaTipo {
        TipoMovimiento getTipo();

        Long getEntrada();

        Long getSalida();

        Long getTotal();
    }

    interface SumaUsuario {
        UUID getUsuarioId();

        Long getEntrada();

        Long getSalida();

        Long getConsultas();
    }

    interface SumaDia {
        java.time.LocalDate getDia();

        Long getEntrada();

        Long getSalida();
    }

    interface Totales {
        Long getEntrada();

        Long getSalida();

        Long getMovimientos();
    }

    @Query("select m.tipo as tipo, coalesce(sum(m.entrada), 0) as entrada, coalesce(sum(m.salida), 0) as salida, "
            + "coalesce(sum(m.total), 0) as total from MovimientoTokens m "
            + "where m.usuarioId = :usuario and m.creado >= :desde group by m.tipo")
    List<SumaTipo> sumarPorTipo(@Param("usuario") UUID usuario, @Param("desde") Instant desde);

    @Query("select coalesce(sum(m.total), 0) from MovimientoTokens m "
            + "where m.usuarioId = :usuario and m.tipo = :tipo and m.creado >= :vigentesDesde")
    long sumarReservasVigentes(@Param("usuario") UUID usuario, @Param("tipo") TipoMovimiento tipo,
                               @Param("vigentesDesde") Instant vigentesDesde);

    @Query("select coalesce(sum(m.entrada), 0) as entrada, coalesce(sum(m.salida), 0) as salida, count(m) as movimientos "
            + "from MovimientoTokens m where m.tipo in :tipos and m.creado >= :desde")
    Totales totales(@Param("tipos") Collection<TipoMovimiento> tipos, @Param("desde") Instant desde);

    @Query("select cast(m.creado as LocalDate) as dia, sum(m.entrada) as entrada, sum(m.salida) as salida "
            + "from MovimientoTokens m where m.tipo in :tipos and m.creado >= :desde "
            + "group by cast(m.creado as LocalDate) order by cast(m.creado as LocalDate)")
    List<SumaDia> sumarPorDia(@Param("tipos") Collection<TipoMovimiento> tipos, @Param("desde") Instant desde);

    @Query("select m.usuarioId as usuarioId, sum(m.entrada) as entrada, sum(m.salida) as salida, count(m) as consultas "
            + "from MovimientoTokens m where m.tipo in :tipos and m.creado >= :desde "
            + "group by m.usuarioId order by sum(m.total) desc")
    List<SumaUsuario> sumarPorUsuario(@Param("tipos") Collection<TipoMovimiento> tipos, @Param("desde") Instant desde,
                                      Pageable pagina);

    List<MovimientoTokens> findByUsuarioIdAndTipoNotOrderByCreadoDesc(UUID usuarioId, TipoMovimiento excluido, Pageable pagina);

    List<MovimientoTokens> findByTipoNotOrderByCreadoDesc(TipoMovimiento excluido, Pageable pagina);

    void deleteByUsuarioId(UUID usuarioId);
}
