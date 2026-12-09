package com.tizaia.cuentas;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface RepositorioUsuarios extends JpaRepository<Usuario, UUID> {
    @EntityGraph(attributePaths = "institucion")
    Optional<Usuario> findBySub(String sub);

    @EntityGraph(attributePaths = "institucion")
    List<Usuario> findAllByOrderByCreadoAsc();

    @EntityGraph(attributePaths = "institucion")
    List<Usuario> findAllByOrderByCreadoDesc();

    @EntityGraph(attributePaths = "institucion")
    List<Usuario> findTop5ByOrderByCreadoDesc();

    @EntityGraph(attributePaths = "institucion")
    Optional<Usuario> findDetalladoById(UUID id);

    /**
     * Bloquea la fila del usuario hasta terminar la transacción. Serializa las operaciones que dependen de su
     * estado, plan o cupo (consultar, cambiar de plan), de modo que peticiones simultáneas no superen el límite.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Usuario> findWithLockById(UUID id);

    long countByEstado(EstadoCuenta estado);

    long countByRol(Rol rol);

    long countByRolAndEstado(Rol rol, EstadoCuenta estado);
}
