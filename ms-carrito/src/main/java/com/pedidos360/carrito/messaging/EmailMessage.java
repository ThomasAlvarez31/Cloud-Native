package com.pedidos360.carrito.messaging;

public record EmailMessage(
        String destino,
        String asunto,
        String cuerpo,
        String tipo
) {
}
