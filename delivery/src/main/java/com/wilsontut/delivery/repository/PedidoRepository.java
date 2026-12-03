package com.wilsontut.delivery.repository;

import com.wilsontut.delivery.entity.Pedido;
import com.wilsontut.delivery.entity.Usuario;
import com.wilsontut.delivery.enums.EstadoPedido;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {
    List<Pedido> findByClienteOrderByFechaPedidoDesc(Usuario cliente);
    List<Pedido> findByClienteIdOrderByFechaPedidoDesc(Long clienteId);
    List<Pedido> findByEstadoInOrderByFechaPedidoDesc(List<EstadoPedido> estados);

    /**
     * Obtiene el pedido con bloqueo pesimista de escritura. Serializa las
     * cancelaciones/cambios de estado concurrentes sobre el mismo pedido para
     * que solo una operación pueda aplicar la transición.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pedido p WHERE p.id = :id")
    Optional<Pedido> findByIdForUpdate(@Param("id") Long id);
}
