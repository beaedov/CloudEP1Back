package com.pedidos360.rabbitadmin.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.NoSuchElementException;

/** Traduce los errores de RabbitMQ a códigos HTTP entendibles. */
@RestControllerAdvice
public class ManejoErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejoErrores.class);

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> noExiste(NoSuchElementException ex) {
        return respuesta(HttpStatus.NOT_FOUND, "No existe", ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> yaExiste(IllegalStateException ex) {
        return respuesta(HttpStatus.CONFLICT, "Ya existe", ex.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class})
    public ResponseEntity<Map<String, String>> invalido(Exception ex) {
        return respuesta(HttpStatus.BAD_REQUEST, "Solicitud inválida", ex.getMessage());
    }

    @ExceptionHandler(AmqpException.class)
    public ResponseEntity<Map<String, String>> amqp(AmqpException ex) {
        Throwable causa = ex.getCause();
        return respuesta(HttpStatus.BAD_REQUEST, "RabbitMQ rechazó la operación",
                causa != null ? causa.getMessage() : ex.getMessage());
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<Map<String, String>> consola(RestClientException ex) {
        return respuesta(HttpStatus.SERVICE_UNAVAILABLE, "Consola de RabbitMQ no responde",
                "revise que el puerto 15672 esté accesible");
    }

    private ResponseEntity<Map<String, String>> respuesta(HttpStatus status, String error, String mensaje) {
        log.warn("RABBIT-ADMIN | {} | {}", status, mensaje);
        return ResponseEntity.status(status).body(Map.of("error", error, "mensaje", String.valueOf(mensaje)));
    }
}
