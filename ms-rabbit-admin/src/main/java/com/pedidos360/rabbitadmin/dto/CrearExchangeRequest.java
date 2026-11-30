package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

/** Datos para crear un exchange. tipo: direct | topic | fanout | headers */
public record CrearExchangeRequest(
        @NotBlank String nombre,
        @NotBlank String tipo,
        Boolean durable
) {
}
