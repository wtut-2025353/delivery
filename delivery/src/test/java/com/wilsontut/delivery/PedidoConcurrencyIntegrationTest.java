package com.wilsontut.delivery;

import com.wilsontut.delivery.entity.Comercio;
import com.wilsontut.delivery.entity.Producto;
import com.wilsontut.delivery.entity.Usuario;
import com.wilsontut.delivery.enums.CategoriaComercio;
import com.wilsontut.delivery.enums.EstadoPedido;
import com.wilsontut.delivery.enums.Rol;
import com.wilsontut.delivery.exception.InsufficientStockException;
import com.wilsontut.delivery.exception.InvalidStatusException;
import com.wilsontut.delivery.model.CrearPedidoRequest;
import com.wilsontut.delivery.model.DetallePedidoRequest;
import com.wilsontut.delivery.repository.ComercioRepository;
import com.wilsontut.delivery.repository.DetallePedidoRepository;
import com.wilsontut.delivery.repository.PedidoRepository;
import com.wilsontut.delivery.repository.ProductoRepository;
import com.wilsontut.delivery.repository.UsuarioRepository;
import com.wilsontut.delivery.service.PedidoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class PedidoConcurrencyIntegrationTest {

    private static final int STOCK_INICIAL = 10;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private DetallePedidoRepository detallePedidoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private ComercioRepository comercioRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    private Usuario cliente;
    private Producto producto;

    @BeforeEach
    void setUp() {
        detallePedidoRepository.deleteAll();
        pedidoRepository.deleteAll();
        productoRepository.deleteAll();
        comercioRepository.deleteAll();
        usuarioRepository.deleteAll();

        cliente = usuarioRepository.save(Usuario.builder()
                .nombre("Cliente Concurrencia")
                .direccion("Zona 10")
                .telefono("5555-0000")
                .email("concurrencia@test.com")
                .password("no-usada-en-esta-prueba")
                .rol(Rol.CLIENTE)
                .build());

        Comercio comercio = comercioRepository.save(Comercio.builder()
                .nombre("Comercio Concurrencia")
                .categoria(CategoriaComercio.RESTAURANTE)
                .direccion("Zona 1")
                .abierto(true)
                .build());

        producto = productoRepository.save(Producto.builder()
                .comercio(comercio)
                .nombre("Producto Concurrencia")
                .precio(new BigDecimal("10.00"))
                .stock(STOCK_INICIAL)
                .disponible(true)
                .build());
    }

    @AfterEach
    void tearDown() {
        detallePedidoRepository.deleteAll();
        pedidoRepository.deleteAll();
        productoRepository.deleteAll();
        comercioRepository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    @DisplayName("Pedidos concurrentes no pueden vender más stock del disponible")
    void pedidosConcurrentesNoVendenStockDeMas() throws Exception {
        int intentos = 20;
        ExecutorService executor = Executors.newFixedThreadPool(intentos);
        CountDownLatch inicio = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();

        for (int i = 0; i < intentos; i++) {
            resultados.add(executor.submit(() -> {
                inicio.await();
                try {
                    pedidoService.crearPedido(pedidoDe(1), cliente.getEmail());
                    return true;
                } catch (InsufficientStockException ex) {
                    return false;
                }
            }));
        }

        inicio.countDown();
        int pedidosCreados = 0;
        for (Future<Boolean> resultado : resultados) {
            if (resultado.get(30, TimeUnit.SECONDS)) {
                pedidosCreados++;
            }
        }

        apagar(executor);

        assertEquals(STOCK_INICIAL, pedidosCreados, "Solo deben aceptarse tantos pedidos como stock había");
        assertEquals(0, stockActual(), "El stock no puede quedar negativo");
        assertEquals(STOCK_INICIAL, pedidoRepository.count());
    }

    @Test
    @DisplayName("Cancelaciones concurrentes restauran el stock una sola vez")
    void cancelacionesConcurrentesRestauranStockUnaSolaVez() throws Exception {
        Long pedidoId = pedidoService.crearPedido(pedidoDe(2), cliente.getEmail()).getId();
        assertEquals(STOCK_INICIAL - 2, stockActual());

        int intentos = 10;
        ExecutorService executor = Executors.newFixedThreadPool(intentos);
        CountDownLatch inicio = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();

        for (int i = 0; i < intentos; i++) {
            resultados.add(executor.submit(() -> {
                inicio.await();
                try {
                    pedidoService.cancelarPedido(pedidoId, cliente.getEmail());
                    return true;
                } catch (InvalidStatusException ex) {
                    return false;
                }
            }));
        }

        inicio.countDown();
        int cancelacionesExitosas = 0;
        for (Future<Boolean> resultado : resultados) {
            if (resultado.get(30, TimeUnit.SECONDS)) {
                cancelacionesExitosas++;
            }
        }

        apagar(executor);

        assertEquals(1, cancelacionesExitosas, "Solo una cancelación debe aplicarse");
        assertEquals(STOCK_INICIAL, stockActual(), "El stock debe restaurarse exactamente una vez");
        assertEquals(EstadoPedido.CANCELADO,
                pedidoRepository.findById(pedidoId).orElseThrow().getEstado());
    }

    @Test
    @DisplayName("Un pedido con varios productos revierte todos los descuentos si uno falla")
    void pedidoConVariosProductosRevierteDescuentosSiFallaUno() {
        Producto segundoProducto = productoRepository.save(Producto.builder()
                .comercio(producto.getComercio())
                .nombre("Producto sin stock suficiente")
                .precio(new BigDecimal("20.00"))
                .stock(1)
                .disponible(true)
                .build());

        CrearPedidoRequest request = CrearPedidoRequest.builder()
                .items(List.of(
                        DetallePedidoRequest.builder()
                                .productoId(producto.getId())
                                .cantidad(1)
                                .build(),
                        DetallePedidoRequest.builder()
                                .productoId(segundoProducto.getId())
                                .cantidad(5)
                                .build()
                ))
                .build();

        assertThrows(InsufficientStockException.class,
                () -> pedidoService.crearPedido(request, cliente.getEmail()));

        assertEquals(STOCK_INICIAL, stockActual(),
                "El descuento del primer producto debe revertirse junto con toda la transacción");
        assertEquals(1, productoRepository.findById(segundoProducto.getId()).orElseThrow().getStock());
        assertEquals(0, pedidoRepository.count(), "No debe persistirse un pedido incompleto");
    }

    private CrearPedidoRequest pedidoDe(int cantidad) {
        return CrearPedidoRequest.builder()
                .items(List.of(DetallePedidoRequest.builder()
                        .productoId(producto.getId())
                        .cantidad(cantidad)
                        .build()))
                .build();
    }

    private int stockActual() {
        return productoRepository.findById(producto.getId()).orElseThrow().getStock();
    }

    private void apagar(ExecutorService executor) throws InterruptedException {
        executor.shutdown();
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "El pool de hilos no terminó a tiempo");
    }
}
