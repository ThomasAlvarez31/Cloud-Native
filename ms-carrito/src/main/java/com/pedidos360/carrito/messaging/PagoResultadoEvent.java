package com.pedidos360.carrito.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PagoResultadoEvent(
        String tipo,
        Long pedidoId,
        String usuarioId,
        String emailCliente,
        Double monto,
        String metodoPago,
        String estadoPago,
        String motivo,
        Instant fecha,
        String servicio
) {
}
