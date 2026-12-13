package com.pedidos360.carrito.messaging;

import com.pedidos360.carrito.model.Pedido;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EmailPublisher {
    private static final Logger log = LoggerFactory.getLogger(EmailPublisher.class);

    public static final String TIPO_PEDIDO_REGISTRADO = "PEDIDO_REGISTRADO";
    public static final String TIPO_PAGO_APROBADO = "PAGO_APROBADO";
    public static final String TIPO_PAGO_RECHAZADO = "PAGO_RECHAZADO";
    public static final String TIPO_CAMBIO_ESTADO = "CAMBIO_ESTADO";

    private final RabbitTemplate rabbitTemplate;

    @Value("${app.rabbitmq.exchange:pedidos360.exchange}")
    private String exchangeName;

    @Value("${app.rabbitmq.routing-key-email:pedidos360.emails.routing}")
    private String routingKeyEmail;

    public EmailPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publicarPedidoRegistrado(String destino, String nombre, Pedido pedido) {
        String cuerpo = PlantillaEmails.envoltorio(
                "Pedido #" + pedido.getId() + " registrado",
                PlantillaEmails.resumenPedido(pedido, nombre)
                        + PlantillaEmails.cierre(
                                "Recibimos tu pedido y ya lo estamos preparando. "
                                        + "El pago aún no se ha procesado: cuando lo hagas recibirás la confirmación. "
                                        + "Gracias por comprar en Pedidos360."));
        publicar(destino, pedido, "Pedidos360 - Pedido #" + pedido.getId() + " registrado",
                cuerpo, TIPO_PEDIDO_REGISTRADO);
    }

    public void publicarPagoAprobado(String destino, String nombre, Pedido pedido) {
        String cuerpo = PlantillaEmails.envoltorio(
                "Pago aprobado - Pedido #" + pedido.getId(),
                PlantillaEmails.aviso("#dcfce7", "Tu pago fue aprobado. El pedido está confirmado.")
                        + PlantillaEmails.resumenPedido(pedido, nombre)
                        + PlantillaEmails.cierre("Gracias por comprar en Pedidos360."));
        publicar(destino, pedido, "Pedidos360 - Pago aprobado (pedido #" + pedido.getId() + ")",
                cuerpo, TIPO_PAGO_APROBADO);
    }

    public void publicarPagoRechazado(String destino, String nombre, Pedido pedido) {
        String cuerpo = PlantillaEmails.envoltorio(
                "Pago rechazado - Pedido #" + pedido.getId(),
                PlantillaEmails.aviso("#fee2e2", "Tu pago fue rechazado. El pedido quedó cancelado.")
                        + PlantillaEmails.resumenPedido(pedido, nombre)
                        + PlantillaEmails.cierre(
                                "No se realizó ningún cobro. Tus productos siguen en el carrito "
                                        + "para que puedas intentarlo nuevamente."));
        publicar(destino, pedido, "Pedidos360 - Pago rechazado (pedido #" + pedido.getId() + ")",
                cuerpo, TIPO_PAGO_RECHAZADO);
    }

    public void publicarCambioEstado(String destino, String nombre, Pedido pedido) {
        String color = switch (pedido.getEstado()) {
            case ENTREGADO, CONFIRMADO -> "#dcfce7";
            case CANCELADO -> "#fee2e2";
            default -> "#dbeafe";
        };

        String cuerpo = PlantillaEmails.envoltorio(
                "Actualizacion del pedido #" + pedido.getId(),
                PlantillaEmails.aviso(color,
                        "El estado de tu pedido cambio a: " + PlantillaEmails.etiquetaEstado(pedido))
                        + PlantillaEmails.resumenPedido(pedido, nombre)
                        + PlantillaEmails.cierre(
                                "Puedes consultar el detalle de tus compras en la seccion "
                                        + "\"Mis pedidos\" de Pedidos360."));

        publicar(destino, pedido, "Pedidos360 - Pedido #" + pedido.getId() + ": "
                        + PlantillaEmails.etiquetaEstado(pedido),
                cuerpo, TIPO_CAMBIO_ESTADO);
    }

    private void publicar(String destino, Pedido pedido, String asunto, String cuerpo, String tipo) {
        if (destino == null || destino.isBlank()) {
            log.warn("No se publica el evento {} del pedido {}: el token no incluye email (preferred_username)",
                    tipo, pedido.getId());
            return;
        }

        EmailMessage mensaje = new EmailMessage(destino, asunto, cuerpo, tipo);

        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKeyEmail, mensaje);
            log.info("Evento {} del pedido {} publicado en {}/{} -> {}",
                    tipo, pedido.getId(), exchangeName, routingKeyEmail, destino);
        } catch (AmqpException e) {
            log.error("No se pudo publicar el evento {} del pedido {}: {}",
                    tipo, pedido.getId(), e.getMessage(), e);
        }
    }
}
