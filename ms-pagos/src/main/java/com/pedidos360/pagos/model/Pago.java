package com.pedidos360.pagos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pagos", uniqueConstraints = @UniqueConstraint(columnNames = "pedidoId"))
public class Pago {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long pedidoId;

    @Column(nullable = false)
    private String usuarioId;

    @Column(nullable = false)
    private Double monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MetodoPago metodoPago;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoPago estado;

    private String motivo;

    private String tarjetaEnmascarada;

    private String transaccionId;

    @Column(nullable = false)
    private Instant fecha;

    public Pago() {
    }

    public Pago(Long pedidoId, String usuarioId, Double monto,
                MetodoPago metodoPago, EstadoPago estado, String motivo) {
        this(pedidoId, usuarioId, monto, metodoPago, estado, motivo, null);
    }

    public Pago(Long pedidoId, String usuarioId, Double monto,
                MetodoPago metodoPago, EstadoPago estado, String motivo, String tarjetaEnmascarada) {
        this.pedidoId = pedidoId;
        this.usuarioId = usuarioId;
        this.monto = monto;
        this.metodoPago = metodoPago;
        this.estado = estado;
        this.motivo = motivo;
        this.tarjetaEnmascarada = tarjetaEnmascarada;
        this.transaccionId = UUID.randomUUID().toString();
        this.fecha = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPedidoId() {
        return pedidoId;
    }

    public String getUsuarioId() {
        return usuarioId;
    }

    public Double getMonto() {
        return monto;
    }

    public MetodoPago getMetodoPago() {
        return metodoPago;
    }

    public EstadoPago getEstado() {
        return estado;
    }

    public void setEstado(EstadoPago estado) {
        this.estado = estado;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getTarjetaEnmascarada() {
        return tarjetaEnmascarada;
    }

    public String getTransaccionId() {
        return transaccionId;
    }

    public void setTransaccionId(String transaccionId) {
        this.transaccionId = transaccionId;
    }

    public Instant getFecha() {
        return fecha;
    }
}
