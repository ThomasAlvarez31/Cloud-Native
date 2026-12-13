package com.pedidos360.monitoreo.model;

public record EventoMonitor(
        String tipo,
        Long pedidoId,
        String usuarioId,
        Double monto,
        String estadoPedido,
        String estadoPago,
        String metodoPago,
        String detalle,
        String fecha,
        String servicio,
        String topico,
        Integer particion,
        Long offset) {
    public EventoMonitor enPosicion(String topico, int particion, long offset) {
        return new EventoMonitor(tipo, pedidoId, usuarioId, monto, estadoPedido, estadoPago,
                metodoPago, detalle, fecha, servicio, topico, particion, offset);
    }
}
