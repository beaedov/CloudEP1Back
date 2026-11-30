package com.pedidos360.rabbitadmin.service;

import com.pedidos360.rabbitadmin.dto.BindingRequest;
import com.pedidos360.rabbitadmin.dto.CrearColaRequest;
import com.pedidos360.rabbitadmin.dto.CrearExchangeRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Exchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * Lógica de administración del clúster RabbitMQ.
 *
 *  - Crear / eliminar / purgar colas, exchanges y bindings -> RabbitAdmin (protocolo AMQP)
 *  - Listar colas, exchanges, bindings y nodos            -> API HTTP de la consola (puerto 15672)
 */
@Service
public class RabbitAdminService {

    private static final Logger log = LoggerFactory.getLogger(RabbitAdminService.class);
    private static final Set<String> TIPOS_VALIDOS = Set.of("direct", "topic", "fanout", "headers");

    private final RabbitAdmin rabbitAdmin;
    private final RestClient api;

    public RabbitAdminService(RabbitAdmin rabbitAdmin,
                              RabbitProperties props,
                              @Value("${app.rabbit.management-url}") String managementUrl) {
        this.rabbitAdmin = rabbitAdmin;
        this.api = RestClient.builder()
                .baseUrl(managementUrl + "/api")
                .defaultHeaders(h -> h.setBasicAuth(props.getUsername(), props.getPassword()))
                .build();
    }

    // ===================== Colas =====================

    public Map<String, Object> crearCola(CrearColaRequest req) {
        if (rabbitAdmin.getQueueInfo(req.nombre()) != null) {
            throw new IllegalStateException("La cola '" + req.nombre() + "' ya existe");
        }
        QueueBuilder builder = (req.durable() == null || req.durable())
                ? QueueBuilder.durable(req.nombre())
                : QueueBuilder.nonDurable(req.nombre());
        if (req.deadLetterExchange() != null && !req.deadLetterExchange().isBlank()) {
            builder.withArgument("x-dead-letter-exchange", req.deadLetterExchange());
            if (req.deadLetterRoutingKey() != null) {
                builder.withArgument("x-dead-letter-routing-key", req.deadLetterRoutingKey());
            }
        }
        if (req.ttlMs() != null) {
            builder.withArgument("x-message-ttl", req.ttlMs());
        }
        Queue cola = builder.build();
        rabbitAdmin.declareQueue(cola);
        log.info("RABBIT-ADMIN | cola creada: {} args={}", cola.getName(), cola.getArguments());
        return describirCola(req.nombre());
    }

    public Map<String, Object> describirCola(String nombre) {
        QueueInformation info = rabbitAdmin.getQueueInfo(nombre);
        if (info == null) throw new NoSuchElementException("La cola '" + nombre + "' no existe");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("nombre", info.getName());
        r.put("mensajes", info.getMessageCount());
        r.put("consumidores", info.getConsumerCount());
        return r;
    }

    public void eliminarCola(String nombre) {
        describirCola(nombre); // 404 si no existe
        rabbitAdmin.deleteQueue(nombre);
        log.info("RABBIT-ADMIN | cola eliminada: {}", nombre);
    }

    public int purgarCola(String nombre) {
        describirCola(nombre);
        int borrados = rabbitAdmin.purgeQueue(nombre);
        log.info("RABBIT-ADMIN | cola purgada: {} ({} mensajes)", nombre, borrados);
        return borrados;
    }

    public List<Map<String, Object>> listarColas() {
        List<Map<String, Object>> colas = api.get().uri("/queues").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return colas.stream().map(c -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("nombre", c.get("name"));
            r.put("tipo", c.get("type"));
            r.put("nodo", c.get("node"));
            r.put("mensajes", c.get("messages"));
            r.put("consumidores", c.get("consumers"));
            r.put("argumentos", c.get("arguments"));
            return r;
        }).toList();
    }

    // ===================== Exchanges =====================

    public void crearExchange(CrearExchangeRequest req) {
        String tipo = req.tipo().toLowerCase();
        if (!TIPOS_VALIDOS.contains(tipo)) {
            throw new IllegalArgumentException("Tipo inválido '" + req.tipo() + "'. Use: " + TIPOS_VALIDOS);
        }
        boolean durable = req.durable() == null || req.durable();
        Exchange exchange = new ExchangeBuilder(req.nombre(), tipo).durable(durable).build();
        rabbitAdmin.declareExchange(exchange);
        log.info("RABBIT-ADMIN | exchange creado: {} ({})", req.nombre(), tipo);
    }

    public void eliminarExchange(String nombre) {
        boolean ok = rabbitAdmin.deleteExchange(nombre);
        if (!ok) throw new NoSuchElementException("No se pudo eliminar el exchange '" + nombre + "'");
        log.info("RABBIT-ADMIN | exchange eliminado: {}", nombre);
    }

    public List<Map<String, Object>> listarExchanges() {
        List<Map<String, Object>> exchanges = api.get().uri("/exchanges").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return exchanges.stream()
                .filter(e -> !String.valueOf(e.get("name")).isEmpty()
                        && !String.valueOf(e.get("name")).startsWith("amq."))
                .map(e -> {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("nombre", e.get("name"));
                    r.put("tipo", e.get("type"));
                    r.put("durable", e.get("durable"));
                    return r;
                }).toList();
    }

    // ===================== Bindings =====================

    public void crearBinding(BindingRequest req) {
        String rk = req.routingKey() == null ? "" : req.routingKey();
        Binding binding = new Binding(req.cola(), Binding.DestinationType.QUEUE, req.exchange(), rk, null);
        rabbitAdmin.declareBinding(binding);
        log.info("RABBIT-ADMIN | binding creado: {} --[{}]--> {}", req.exchange(), rk, req.cola());
    }

    public void eliminarBinding(BindingRequest req) {
        String rk = req.routingKey() == null ? "" : req.routingKey();
        Binding binding = new Binding(req.cola(), Binding.DestinationType.QUEUE, req.exchange(), rk, null);
        rabbitAdmin.removeBinding(binding);
        log.info("RABBIT-ADMIN | binding eliminado: {} --[{}]--> {}", req.exchange(), rk, req.cola());
    }

    public List<Map<String, Object>> listarBindings() {
        List<Map<String, Object>> bindings = api.get().uri("/bindings").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return bindings.stream()
                .filter(b -> !String.valueOf(b.get("source")).isEmpty()) // omite el exchange por defecto
                .map(b -> {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("exchange", b.get("source"));
                    r.put("destino", b.get("destination"));
                    r.put("routingKey", b.get("routing_key"));
                    return r;
                }).toList();
    }

    // ===================== Clúster =====================

    public List<Map<String, Object>> nodos() {
        List<Map<String, Object>> nodos = api.get().uri("/nodes").retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return nodos.stream().map(n -> {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("nombre", n.get("name"));
            r.put("activo", n.get("running"));
            r.put("tipo", n.get("type"));
            return r;
        }).toList();
    }
}
