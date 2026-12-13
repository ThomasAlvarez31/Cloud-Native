package com.pedidos360.pagos.dto;

public record SolicitudPago(
        Long pedidoId,
        String usuarioId,
        Double monto,
        String metodoPago,
        Boolean simularRechazo,
        String numeroTarjeta,
        String titular,
        String vencimiento,
        String cvv,
        String tokenWebpay,
        String emailCliente
) {
    public SolicitudPago(Long pedidoId, String usuarioId, Double monto,
                         String metodoPago, Boolean simularRechazo) {
        this(pedidoId, usuarioId, monto, metodoPago, simularRechazo,
                null, null, null, null, null, null);
    }

    public boolean esRechazoSimulado() {
        return Boolean.TRUE.equals(simularRechazo);
    }

    public String numeroTarjetaLimpio() {
        if (numeroTarjeta == null) return null;
        return numeroTarjeta.replaceAll("[\\s-]", "").trim();
    }
}
