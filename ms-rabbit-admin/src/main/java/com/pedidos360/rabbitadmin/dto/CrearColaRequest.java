package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Datos para crear una cola.
 * Si se indica deadLetterExchange, la cola queda asociada a una DLX:
 * los mensajes rechazados o expirados se redirigen a ese exchange.
 */
public record CrearColaRequest(
        @NotBlank String nombre,
        Boolean durable,
        String deadLetterExchange,
        String deadLetterRoutingKey,
        Integer ttlMs
) {
}
