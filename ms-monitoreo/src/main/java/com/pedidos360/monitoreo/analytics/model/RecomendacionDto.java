package com.pedidos360.monitoreo.analytics.model;

public record RecomendacionDto(
        Long productoId,
        String nombre,
        String categoria,
        Double precio,
        String imagenUrl,
        String motivo,
        double afinidad
) {
}
