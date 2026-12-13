package com.pedidos360.carrito.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pedidos360.carrito.model.Pedido;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class MonitorPublisher {
    private static final Logger log = LoggerFactory.getLogger(MonitorPublisher.class);

    public static final String TOPICO = "pedidos360.monitoreo";

    public static final String TOPICO_NAVEGACION = "pedidos360.navegacion";

    @Value("${app.kafka.topic-monitoreo:pedidos360.monitoreo}")
    private String topicoMonitoreo;

    @Value("${app.kafka.topic-navegacion:pedidos360.navegacion}")
    private String topicoNavegacion;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public MonitorPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publicarNavegacion(String usuarioId, String tipoEvento, Long productoId,
                                   String nombreProducto, String categoria, Double precio) {
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("usuarioId", usuarioId != null && !usuarioId.isBlank() ? usuarioId : "anonimo");
        evento.put("tipoEvento", tipoEvento);
        evento.put("productoId", productoId);
        evento.put("nombreProducto", nombreProducto);
        evento.put("categoria", categoria != null && !categoria.isBlank() ? categoria : "General");
        evento.put("precio", precio != null ? precio : 0.0);
        evento.put("timestamp", Instant.now().toString());

        try {
            String json = objectMapper.writeValueAsString(evento);
            kafkaTemplate.send(topicoNavegacion, String.valueOf(productoId), json).whenComplete((resultado, error) -> {
                if (error != null) {
                    log.error("No se pudo publicar el evento {} del producto {} en Kafka: {}",
                            tipoEvento, productoId, error.getMessage());
                } else {
                    log.info("Evento {} del producto {} publicado en Kafka (topico {})",
                            tipoEvento, productoId, topicoNavegacion);
                }
            });
        } catch (JsonProcessingException e) {
            log.error("No se pudo serializar el evento {} del producto {}: {}",
                    tipoEvento, productoId, e.getMessage());
        }
    }

    public void publicarPedidoRegistrado(Pedido pedido) {
        publicar("PEDIDO_REGISTRADO", pedido, "Pedido creado y pendiente de pago");
    }

    public void publicarPagoAprobado(Pedido pedido) {
        publicar("PAGO_APROBADO", pedido, "Pago aprobado por ms-pagos");
    }

    public void publicarPagoRechazado(Pedido pedido) {
        publicar("PAGO_RECHAZADO", pedido, "Pago rechazado; pedido cancelado y carrito restaurado");
    }

    public void publicarCambioEstado(Pedido pedido) {
        publicar("CAMBIO_ESTADO", pedido, "Cambio de estado logistico a " + pedido.getEstado());
    }

    private void publicar(String tipo, Pedido pedido, String detalle) {
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("tipo", tipo);
        evento.put("pedidoId", pedido.getId());
        evento.put("usuarioId", pedido.getUsuarioId());
        evento.put("monto", pedido.getTotal());
        evento.put("estadoPedido", pedido.getEstado() == null ? null : pedido.getEstado().name());
        evento.put("estadoPago", pedido.getEstadoPago() == null ? null : pedido.getEstadoPago().name());
        evento.put("metodoPago", pedido.getMetodoPago() == null ? null : pedido.getMetodoPago().name());
        evento.put("detalle", detalle);
        evento.put("fecha", Instant.now().toString());
        evento.put("servicio", "ms-carrito");

        try {
            String json = objectMapper.writeValueAsString(evento);
            // La clave es el pedido: así sus eventos caen en la misma partición y mantienen el orden.
            kafkaTemplate.send(topicoMonitoreo, String.valueOf(pedido.getId()), json).whenComplete((resultado, error) -> {
                if (error != null) {
                    log.error("No se pudo publicar el evento {} del pedido {} en Kafka: {}",
                            tipo, pedido.getId(), error.getMessage());
                } else {
                    log.info("Evento {} del pedido {} publicado en Kafka (topico {}, particion {})",
                            tipo, pedido.getId(), topicoMonitoreo,
                            resultado.getRecordMetadata().partition());
                }
            });
        } catch (JsonProcessingException e) {
            log.error("No se pudo serializar el evento {} del pedido {}: {}",
                    tipo, pedido.getId(), e.getMessage());
        }
    }
}
