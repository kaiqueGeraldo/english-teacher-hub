package com.englishteacherhub.api.domain.professor;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record Login(
        @Email(message = "E-mail inválido.") @NotBlank(message = "Campo obrigatório.")
        @Size(max = 254, message = "Use no máximo {max} caracteres.") String email,
        @NotBlank(message = "Campo obrigatório.") String senha
) {
    @Override
    public String toString() {
        return "Login[oculto]";
    }
}
