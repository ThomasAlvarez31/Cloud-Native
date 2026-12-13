package com.pedidos360.email.model;

public record MensajeEmail(
        String destino,
        String asunto,
        String cuerpo,
        String tipo
) {
}
