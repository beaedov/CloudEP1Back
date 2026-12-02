package com.pedidos360.backend.messaging.consumer.dlq;

import com.pedidos360.backend.messaging.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Component
public class DeadLetterConsumer {
    private static final Logger log = LoggerFactory.getLogger(DeadLetterConsumer.class);

    @RabbitListener(queues = {
            RabbitMQConfig.NOTIFICACIONES_DLQ,
            RabbitMQConfig.TICKETS_DLQ,
            RabbitMQConfig.DOCUMENTOS_DLQ
    }, ackMode = "AUTO")
    public void registrar(Message mensaje) {
        MessageProperties props = mensaje.getMessageProperties();
        String dlq = props.getConsumerQueue();
        String cuerpo = new String(mensaje.getBody(), StandardCharsets.UTF_8);

        String colaOrigen = "desconocida";
        String motivo = "desconocido";
        Object intentos = 1;
        Object xDeath = props.getHeaders().get("x-death");
        if (xDeath instanceof List<?> lista && !lista.isEmpty() && lista.get(0) instanceof Map<?, ?> muerte) {
            colaOrigen = String.valueOf(muerte.get("queue"));
            motivo = String.valueOf(muerte.get("reason"));
            intentos = muerte.get("count");
        }

        log.error("[DLQ] Mensaje no entregado | dlq={} | colaOrigen={} | motivo={} | intentos={} | routingKey={} | contenido={}",
                dlq, colaOrigen, motivo, intentos, props.getReceivedRoutingKey(), cuerpo);
    }
}
