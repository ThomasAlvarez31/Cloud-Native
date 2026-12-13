package com.pedidos360.monitoreo.analytics.service;

import com.pedidos360.monitoreo.analytics.model.EventoNavegacion;
import com.pedidos360.monitoreo.analytics.model.RecomendacionDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RecomendacionService {
    private static final Logger log = LoggerFactory.getLogger(RecomendacionService.class);

    private static final String USUARIO_ANONIMO = "anonimo";
    private static final String USUARIO_DEMO = "00000000-0000-0000-0000-000000000001";
    private static final int EVENTOS_CONSIDERADOS = 20;
    private static final int MAXIMO_RECOMENDACIONES = 4;
    private static final double DECAIMIENTO = 0.5;

    private static final String FOTO = "https://images.unsplash.com/photo-%s?w=600&auto=format&fit=crop&q=80";

    private static final List<RecomendacionDto> CATALOGO = List.of(
            producto(1L, "Laptop Lenovo IdeaPad 3", "Tecnología", 449990.0, "1496181133206-80ce9b88a853"),
            producto(2L, "Mouse Logitech M170", "Tecnología", 14990.0, "1527864550417-7fd91fc51a46"),
            producto(3L, "Teclado Redragon Kumara", "Tecnología", 34990.0, "1587829741301-dc798b83add3"),
            producto(4L, "Audífonos JBL Tune 520BT", "Tecnología", 49990.0, "1505740420928-5e560c06d30e"),
            producto(5L, "Bicicleta urbana Explorer", "Deportes", 189990.0, "1485965120184-e220f721d03e"),
            producto(6L, "Balón Adidas Starlancer", "Deportes", 19990.0, "1614632537190-23e4146777db"),
            producto(7L, "Cafetera italiana 6 tazas", "Hogar", 24990.0, "1517668808822-9ebb02f2a0e6"),
            producto(8L, "Sartén antiadherente 28cm", "Hogar", 12990.0, "1556910103-1c02745aae4d")
    );

    private final DynamoDBService dynamoDBService;

    public RecomendacionService(DynamoDBService dynamoDBService) {
        this.dynamoDBService = dynamoDBService;
    }

    private static RecomendacionDto producto(Long id, String nombre, String categoria, double precio, String foto) {
        return new RecomendacionDto(id, nombre, categoria, precio, String.format(FOTO, foto), "", 0.0);
    }

    public List<RecomendacionDto> obtenerRecomendaciones(String usuarioId, String categoriaFiltro) {
        List<EventoNavegacion> recientes = historialReciente(usuarioId);

        Map<String, Double> pesoCategoria = new HashMap<>();
        Map<Long, Double> pesoProducto = new HashMap<>();
        double factor = 1.0;
        for (EventoNavegacion ev : recientes) {
            double peso = ("AGREGAR_CARRITO".equals(ev.tipoEvento()) ? 3 : 1) * factor;
            if (ev.categoria() != null) {
                pesoCategoria.merge(ev.categoria().toLowerCase(), peso, Double::sum);
            }
            if (ev.productoId() != null) {
                pesoProducto.merge(ev.productoId(), peso, Double::sum);
            }
            factor *= DECAIMIENTO;
        }

        if (categoriaFiltro != null && !categoriaFiltro.isBlank()) {
            pesoCategoria.merge(categoriaFiltro.toLowerCase(), 5.0, Double::sum);
        }

        Long ultimoVisto = recientes.isEmpty() ? null : recientes.get(0).productoId();
        double totalCategorias = pesoCategoria.values().stream().mapToDouble(Double::doubleValue).sum();
        double totalProductos = pesoProducto.values().stream().mapToDouble(Double::doubleValue).sum();
        final double totalCat = totalCategorias;
        final double totalProd = totalProductos;

        List<RecomendacionDto> puntuadas = new ArrayList<>();
        for (RecomendacionDto p : CATALOGO) {
            if (p.productoId().equals(ultimoVisto)) {
                continue;
            }
            double afinCategoria = totalCat == 0 ? 0 : pesoCategoria.getOrDefault(p.categoria().toLowerCase(), 0.0) / totalCat;
            double afinProducto = totalProd == 0 ? 0 : pesoProducto.getOrDefault(p.productoId(), 0.0) / totalProd;
            double puntaje = Math.min(0.99, 0.50 + 0.35 * afinCategoria + 0.14 * afinProducto);
            String motivo = afinCategoria > 0
                    ? "Por tu interés reciente en " + p.categoria()
                    : "Descubre también " + p.categoria();
            puntuadas.add(new RecomendacionDto(p.productoId(), p.nombre(), p.categoria(), p.precio(),
                    p.imagenUrl(), motivo, Math.round(puntaje * 100.0) / 100.0));
        }

        puntuadas.sort(Comparator.comparingDouble(RecomendacionDto::afinidad).reversed());
        List<RecomendacionDto> resultado = puntuadas.subList(0, Math.min(MAXIMO_RECOMENDACIONES, puntuadas.size()));
        log.info("Recomendaciones para '{}': {}", usuarioId, resultado.stream().map(RecomendacionDto::nombre).toList());
        return resultado;
    }

    private List<EventoNavegacion> historialReciente(String usuarioId) {
        List<EventoNavegacion> historial = new ArrayList<>();
        if (usuarioId == null || usuarioId.isBlank()) {
            historial.addAll(dynamoDBService.obtenerHistorialUsuario(USUARIO_ANONIMO));
            historial.addAll(dynamoDBService.obtenerHistorialUsuario(USUARIO_DEMO));
        } else {
            historial.addAll(dynamoDBService.obtenerHistorialUsuario(usuarioId));
        }
        historial.sort(Comparator.comparing(EventoNavegacion::timestamp).reversed());
        return historial.size() > EVENTOS_CONSIDERADOS ? historial.subList(0, EVENTOS_CONSIDERADOS) : historial;
    }
}
