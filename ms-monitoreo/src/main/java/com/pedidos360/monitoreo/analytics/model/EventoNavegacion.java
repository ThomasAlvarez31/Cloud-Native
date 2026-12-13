package com.pedidos360.monitoreo.analytics.model;

import java.time.Instant;

public record EventoNavegacion(
        String usuarioId,
        String tipoEvento,
        Long productoId,
        String nombreProducto,
        String categoria,
        Double precio,
        Instant timestamp
) {
    public EventoNavegacion {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}
