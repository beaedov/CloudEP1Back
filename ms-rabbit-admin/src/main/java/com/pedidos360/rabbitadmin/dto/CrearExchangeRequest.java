package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

public record CrearExchangeRequest(
        @NotBlank String nombre,
        @NotBlank String tipo,
        Boolean durable
) {
}
