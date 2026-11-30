package com.pedidos360.rabbitadmin.controller;

import com.pedidos360.rabbitadmin.dto.BindingRequest;
import com.pedidos360.rabbitadmin.dto.CrearColaRequest;
import com.pedidos360.rabbitadmin.dto.CrearExchangeRequest;
import com.pedidos360.rabbitadmin.service.RabbitAdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * API de administración de RabbitMQ (base: http://localhost:8099/api/rabbit-admin)
 *
 *  GET    /nodos                    nodos del clúster y su estado
 *  GET    /colas                    listar colas (mensajes, consumidores, argumentos DLX)
 *  GET    /colas/{nombre}           detalle de una cola
 *  POST   /colas                    crear cola (opcional: DLX, routing key de DLX, TTL)
 *  DELETE /colas/{nombre}           eliminar cola
 *  DELETE /colas/{nombre}/mensajes  purgar mensajes de la cola
 *  GET    /exchanges                listar exchanges
 *  POST   /exchanges                crear exchange (direct | topic | fanout | headers)
 *  DELETE /exchanges/{nombre}       eliminar exchange
 *  GET    /bindings                 listar bindings
 *  POST   /bindings                 crear binding  { cola, exchange, routingKey }
 *  DELETE /bindings                 eliminar binding { cola, exchange, routingKey }
 */
@RestController
@RequestMapping("/api/rabbit-admin")
public class RabbitAdminController {

    private final RabbitAdminService service;

    public RabbitAdminController(RabbitAdminService service) {
        this.service = service;
    }

    @GetMapping("/nodos")
    public List<Map<String, Object>> nodos() {
        return service.nodos();
    }

    // -------- Colas --------

    @GetMapping("/colas")
    public List<Map<String, Object>> listarColas() {
        return service.listarColas();
    }

    @GetMapping("/colas/{nombre}")
    public Map<String, Object> describirCola(@PathVariable String nombre) {
        return service.describirCola(nombre);
    }

    @PostMapping("/colas")
    public ResponseEntity<Map<String, Object>> crearCola(@Valid @RequestBody CrearColaRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearCola(req));
    }

    @DeleteMapping("/colas/{nombre}")
    public ResponseEntity<Void> eliminarCola(@PathVariable String nombre) {
        service.eliminarCola(nombre);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/colas/{nombre}/mensajes")
    public Map<String, Object> purgarCola(@PathVariable String nombre) {
        return Map.of("cola", nombre, "mensajesEliminados", service.purgarCola(nombre));
    }

    // -------- Exchanges --------

    @GetMapping("/exchanges")
    public List<Map<String, Object>> listarExchanges() {
        return service.listarExchanges();
    }

    @PostMapping("/exchanges")
    public ResponseEntity<Map<String, String>> crearExchange(@Valid @RequestBody CrearExchangeRequest req) {
        service.crearExchange(req);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("exchange", req.nombre(), "tipo", req.tipo().toLowerCase()));
    }

    @DeleteMapping("/exchanges/{nombre}")
    public ResponseEntity<Void> eliminarExchange(@PathVariable String nombre) {
        service.eliminarExchange(nombre);
        return ResponseEntity.noContent().build();
    }

    // -------- Bindings --------

    @GetMapping("/bindings")
    public List<Map<String, Object>> listarBindings() {
        return service.listarBindings();
    }

    @PostMapping("/bindings")
    public ResponseEntity<Map<String, String>> crearBinding(@Valid @RequestBody BindingRequest req) {
        service.crearBinding(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "exchange", req.exchange(), "cola", req.cola(),
                "routingKey", req.routingKey() == null ? "" : req.routingKey()));
    }

    @DeleteMapping("/bindings")
    public ResponseEntity<Void> eliminarBinding(@Valid @RequestBody BindingRequest req) {
        service.eliminarBinding(req);
        return ResponseEntity.noContent().build();
    }
}
