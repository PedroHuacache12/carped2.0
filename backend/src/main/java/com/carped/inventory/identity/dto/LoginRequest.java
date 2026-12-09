package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.NotBlank;

/** "login" es el usuario o el correo. Se acepta también el nombre antiguo "email". */
public record LoginRequest(@com.fasterxml.jackson.annotation.JsonAlias("email") @NotBlank String login, @NotBlank String password) {}
