package com.pedidos360.carrito.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.pedidos360.carrito.messaging.PagoResultadoEvent;

import java.util.Map;

@Configuration
public class RabbitConfig {
    @Value("${app.rabbitmq.exchange:pedidos360.exchange}")
    private String exchangeName;

    @Value("${app.rabbitmq.queue-email:pedidos360.emails}")
    private String emailQueueName;

    @Value("${app.rabbitmq.queue-email-dlq:pedidos360.emails.dlq}")
    private String emailDlqName;

    @Value("${app.rabbitmq.routing-key-email:pedidos360.emails.routing}")
    private String emailRoutingKey;

    @Value("${app.rabbitmq.queue-pago-resultado:pedidos360.pagos.resultado}")
    private String pagoResultadoQueueName;

    @Value("${app.rabbitmq.queue-pago-resultado-dlq:pedidos360.pagos.resultado.dlq}")
    private String pagoResultadoDlqName;

    @Value("${app.rabbitmq.routing-key-pago-resultado:pedidos360.pagos.resultado.routing}")
    private String pagoResultadoRoutingKey;

    @Bean
    public DirectExchange pedidosExchange() {
        return new DirectExchange(exchangeName, true, false);
    }

    @Bean
    public Queue emailQueue() {
        return QueueBuilder.durable(emailQueueName)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", emailDlqName)
                .build();
    }

    @Bean
    public Queue emailDeadLetterQueue() {
        return QueueBuilder.durable(emailDlqName).build();
    }

    @Bean
    public Binding emailBinding(Queue emailQueue, DirectExchange pedidosExchange) {
        return BindingBuilder.bind(emailQueue).to(pedidosExchange).with(emailRoutingKey);
    }

    @Bean
    public Queue pagoResultadoQueue() {
        return QueueBuilder.durable(pagoResultadoQueueName)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", pagoResultadoDlqName)
                .build();
    }

    @Bean
    public Queue pagoResultadoDeadLetterQueue() {
        return QueueBuilder.durable(pagoResultadoDlqName).build();
    }

    @Bean
    public Binding pagoResultadoBinding(Queue pagoResultadoQueue, DirectExchange pedidosExchange) {
        return BindingBuilder.bind(pagoResultadoQueue).to(pedidosExchange).with(pagoResultadoRoutingKey);
    }

    @Bean
    public MessageConverter messageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper mapper = new DefaultJackson2JavaTypeMapper();
        mapper.setIdClassMapping(Map.of(
                "com.pedidos360.pagos.dto.PagoResultadoEvent", PagoResultadoEvent.class));
        converter.setJavaTypeMapper(mapper);
        return converter;
    }
}
