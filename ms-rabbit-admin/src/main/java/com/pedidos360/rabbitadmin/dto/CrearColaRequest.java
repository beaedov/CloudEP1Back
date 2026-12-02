package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

public record CrearColaRequest(
        @NotBlank String nombre,
        Boolean durable,
        String deadLetterExchange,
        String deadLetterRoutingKey,
        Integer ttlMs
) {
}
