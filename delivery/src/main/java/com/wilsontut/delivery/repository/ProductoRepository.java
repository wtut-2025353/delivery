package com.wilsontut.delivery.repository;

import com.wilsontut.delivery.entity.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long> {
    List<Producto> findByComercioId(Long comercioId);
    List<Producto> findByComercioIdAndDisponibleTrue(Long comercioId);

    /**
     * Descuenta stock de forma atómica. La condición de stock suficiente se
     * evalúa dentro del propio UPDATE, por lo que dos pedidos concurrentes no
     * pueden vender la misma unidad.
     *
     * @return cantidad de filas actualizadas (0 si no hay stock o no está disponible)
     */
    @Modifying
    @Query("""
            UPDATE Producto p
               SET p.stock = p.stock - :cantidad
             WHERE p.id = :productoId
               AND p.disponible = true
               AND p.stock >= :cantidad
            """)
    int descontarStock(@Param("productoId") Long productoId, @Param("cantidad") Integer cantidad);

    /**
     * Restaura stock de forma atómica para evitar pérdidas de actualización
     * cuando coinciden cancelaciones y nuevas compras.
     *
     * @return cantidad de filas actualizadas (0 si el producto no existe)
     */
    @Modifying
    @Query("UPDATE Producto p SET p.stock = p.stock + :cantidad WHERE p.id = :productoId")
    int restaurarStock(@Param("productoId") Long productoId, @Param("cantidad") Integer cantidad);
}
