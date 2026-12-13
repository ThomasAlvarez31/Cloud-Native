package com.pedidos360.carrito.model;

import java.util.Arrays;

public enum EstadoPedido {
    PENDIENTE_PAGO,
    CONFIRMADO,
    EN_PREPARACION,
    ENVIADO,
    ENTREGADO,
    CANCELADO;

    public static EstadoPedido desde(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Debe indicar el estado del pedido");
        }
        String normalizado = valor.trim().toUpperCase().replace('-', '_');
        return Arrays.stream(values())
                .filter(e -> e.name().equals(normalizado) || e.getEtiqueta().equalsIgnoreCase(valor.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Estado de pedido no valido: " + valor));
    }

    public String getEtiqueta() {
        return switch (this) {
            case PENDIENTE_PAGO -> "Pendiente de pago";
            case CONFIRMADO -> "Pagado";
            case EN_PREPARACION -> "En preparacion";
            case ENVIADO -> "Enviado";
            case ENTREGADO -> "Entregado";
            case CANCELADO -> "Cancelado";
        };
    }
}
