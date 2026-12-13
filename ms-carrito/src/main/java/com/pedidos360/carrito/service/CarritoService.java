package com.pedidos360.carrito.service;

import com.pedidos360.carrito.dto.AgregarItemRequest;
import com.pedidos360.carrito.integration.ProductoClient;
import com.pedidos360.carrito.messaging.MonitorPublisher;
import com.pedidos360.carrito.model.*;
import com.pedidos360.carrito.repository.CarritoRepository;
import com.pedidos360.carrito.repository.PedidoRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
public class CarritoService {
    private final CarritoRepository carritoRepository;
    private final PedidoRepository pedidoRepository;
    private final ProductoClient productoClient;
    private final MonitorPublisher monitorPublisher;

    public CarritoService(CarritoRepository carritoRepository,
                           PedidoRepository pedidoRepository,
                           ProductoClient productoClient,
                           MonitorPublisher monitorPublisher) {
        this.carritoRepository = carritoRepository;
        this.pedidoRepository = pedidoRepository;
        this.productoClient = productoClient;
        this.monitorPublisher = monitorPublisher;
    }

    @Transactional
    public Carrito obtenerCarritoActivo(String usuarioId) {
        return carritoRepository.findByUsuarioIdAndEstado(usuarioId, EstadoCarrito.ACTIVO)
                .orElseGet(() -> carritoRepository.save(new Carrito(usuarioId)));
    }

    @Transactional
    public Carrito agregarItem(String usuarioId, AgregarItemRequest request) {
        if (request.cantidad() == null || request.cantidad() <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a 0");
        }

        ProductoClient.ProductoInfo producto = productoClient.buscarProducto(request.productoId());

        Carrito carrito = obtenerCarritoActivo(usuarioId);
        ItemCarrito existente = buscarItemPorProducto(carrito, producto.id());

        int cantidadTotal = request.cantidad() + (existente == null ? 0 : existente.getCantidad());
        if (!producto.conStockDisponible(cantidadTotal)) {
            throw new IllegalArgumentException(
                    "Stock insuficiente para \"" + producto.nombre() + "\": quedan " + producto.stock() + " unidades.");
        }

        if (existente != null) {
            existente.setCantidad(cantidadTotal);
            existente.setImagenUrl(producto.imagenUrl());
        } else {
            carrito.agregarItem(new ItemCarrito(
                    producto.id(), producto.nombre(), producto.precio(),
                    request.cantidad(), producto.imagenUrl()));
        }
        Carrito guardado = carritoRepository.save(carrito);

        monitorPublisher.publicarNavegacion(usuarioId, "AGREGAR_CARRITO", producto.id(),
                producto.nombre(), producto.categoria(), producto.precio());

        return guardado;
    }

    @Transactional
    public Carrito actualizarCantidad(String usuarioId, Long itemId, Integer cantidad) {
        if (cantidad == null || cantidad <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor a 0");
        }

        Carrito carrito = obtenerCarritoActivo(usuarioId);
        ItemCarrito item = buscarItemPorId(carrito, itemId);

        ProductoClient.ProductoInfo producto = productoClient.buscarProducto(item.getProductoId());
        if (!producto.conStockDisponible(cantidad)) {
            throw new IllegalArgumentException(
                    "Stock insuficiente para \"" + producto.nombre() + "\": quedan " + producto.stock() + " unidades.");
        }

        item.setCantidad(cantidad);
        return carritoRepository.save(carrito);
    }

    @Transactional
    public Carrito eliminarItem(String usuarioId, Long itemId) {
        Carrito carrito = obtenerCarritoActivo(usuarioId);
        boolean eliminado = carrito.getItems().removeIf(i -> i.getId().equals(itemId));
        if (!eliminado) {
            throw new NoSuchElementException("Item no encontrado en el carrito: " + itemId);
        }
        return carritoRepository.save(carrito);
    }

    @Transactional
    public Pedido checkout(String usuarioId, MetodoPago metodoPago) {
        if (metodoPago == null) {
            throw new IllegalArgumentException("Debe seleccionar un método de pago");
        }

        Carrito carrito = obtenerCarritoActivo(usuarioId);
        if (carrito.getItems().isEmpty()) {
            throw new IllegalStateException("No se puede confirmar la compra: el carrito está vacío");
        }

        Pedido pedido = new Pedido(usuarioId);
        carrito.getItems().forEach(item -> pedido.agregarItem(ItemPedido.desdeItemCarrito(item)));
        pedido.setTotal(carrito.calcularTotal());
        pedido.setMetodoPago(metodoPago);
        pedido.setEstado(EstadoPedido.PENDIENTE_PAGO);
        pedido.setEstadoPago(EstadoPago.PENDIENTE);

        Pedido pedidoGuardado = pedidoRepository.save(pedido);

        carrito.setEstado(EstadoCarrito.FINALIZADO);
        carritoRepository.save(carrito);

        return pedidoGuardado;
    }

    @Transactional
    public Pedido actualizarEstadoPago(Long pedidoId, EstadoPago estadoPago) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new NoSuchElementException("Pedido no encontrado: " + pedidoId));

        if (estadoPago == null) {
            throw new IllegalArgumentException("El estado de pago es obligatorio");
        }

        if (estadoPago == pedido.getEstadoPago()) {
            return pedido;
        }

        if (estadoPago == EstadoPago.APROBADO) {
            pedido.setEstadoPago(EstadoPago.APROBADO);
            pedido.setEstado(EstadoPedido.CONFIRMADO);
        } else {
            pedido.setEstadoPago(estadoPago);
            pedido.setEstado(EstadoPedido.CANCELADO);
            restaurarCarrito(pedido.getUsuarioId(), pedido);
        }
        return pedidoRepository.save(pedido);
    }

    public java.util.List<Pedido> listarPedidos(String usuarioId) {
        return pedidoRepository.findByUsuarioIdOrderByFechaDesc(usuarioId);
    }

    private static final Map<EstadoPedido, Set<EstadoPedido>> TRANSICIONES = Map.of(
            EstadoPedido.CONFIRMADO, Set.of(EstadoPedido.EN_PREPARACION),
            EstadoPedido.EN_PREPARACION, Set.of(EstadoPedido.ENVIADO),
            EstadoPedido.ENVIADO, Set.of(EstadoPedido.ENTREGADO)
    );

    @Transactional
    public Pedido actualizarEstado(String usuarioId, Long pedidoId, EstadoPedido nuevoEstado) {
        if (nuevoEstado == null) {
            throw new IllegalArgumentException("Debe indicar el estado del pedido");
        }

        Pedido pedido = obtenerPedidoPropietario(usuarioId, pedidoId);
        Set<EstadoPedido> permitidos = TRANSICIONES.getOrDefault(pedido.getEstado(), Set.of());

        if (!permitidos.contains(nuevoEstado)) {
            throw new IllegalStateException(
                    "Transicion de estado no permitida: " + pedido.getEstado() + " -> " + nuevoEstado);
        }

        pedido.setEstado(nuevoEstado);
        return pedidoRepository.save(pedido);
    }

    public Pedido obtenerPedido(String usuarioId, Long id) {
        return obtenerPedidoPropietario(usuarioId, id);
    }

    private Pedido obtenerPedidoPropietario(String usuarioId, Long id) {
        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Pedido no encontrado: " + id));
        if (!pedido.getUsuarioId().equals(usuarioId)) {
            throw new AccessDeniedException("No tienes permiso para ver este pedido");
        }
        return pedido;
    }

    private void restaurarCarrito(String usuarioId, Pedido pedido) {
        Carrito carrito = obtenerCarritoActivo(usuarioId);
        for (ItemPedido item : pedido.getItems()) {
            ItemCarrito repetido = buscarItemPorProducto(carrito, item.getProductoId());
            if (repetido != null) {
                repetido.setCantidad(repetido.getCantidad() + item.getCantidad());
            } else {
                carrito.agregarItem(new ItemCarrito(
                        item.getProductoId(), item.getNombreProducto(), item.getPrecioUnitario(),
                        item.getCantidad(), item.getImagenUrl()));
            }
        }
        carritoRepository.save(carrito);
    }

    private ItemCarrito buscarItemPorProducto(Carrito carrito, Long productoId) {
        return carrito.getItems().stream()
                .filter(i -> productoId != null && productoId.equals(i.getProductoId()))
                .findFirst()
                .orElse(null);
    }

    private ItemCarrito buscarItemPorId(Carrito carrito, Long itemId) {
        return carrito.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Item no encontrado en el carrito: " + itemId));
    }
}
