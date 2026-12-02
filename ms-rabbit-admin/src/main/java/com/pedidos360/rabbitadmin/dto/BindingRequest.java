package com.pedidos360.rabbitadmin.dto;

import jakarta.validation.constraints.NotBlank;

public record BindingRequest(
        @NotBlank String cola,
        @NotBlank String exchange,
        String routingKey
) {
}
