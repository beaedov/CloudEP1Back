package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

/** Une una cola a un exchange con una routing key (en topic admite * y #). */
public record BindingRequest(
        @NotBlank String cola,
        @NotBlank String exchange,
        String routingKey
) {
}
