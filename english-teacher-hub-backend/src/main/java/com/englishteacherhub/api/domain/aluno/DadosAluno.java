package com.englishteacherhub.api.domain.aluno;

import jakarta.validation.constraints.*;

public record DadosAluno(
        @NotBlank(message = "Campo obrigatório.") @Size(max = 150, message = "Use no máximo {max} caracteres.") String nome,
        @Size(max = 16) @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Informe o WhatsApp com código do país.") String whatsapp,
        @Email(message = "E-mail inválido.") @Size(max = 254, message = "Use no máximo {max} caracteres.") String email,
        @NotNull(message = "Campo obrigatório.") Nivel nivel,
        @NotBlank(message = "Campo obrigatório.") @Size(max = 1000, message = "Use no máximo {max} caracteres.") String objetivo,
        @NotNull(message = "Campo obrigatório.") @Pattern(regexp = "#[a-fA-F0-9]{6}", message = "Use a cor no formato #RRGGBB.") String cor,
        @NotNull(message = "Campo obrigatório.") StatusAluno status,
        @Size(max = 5000, message = "Use no máximo {max} caracteres.") String observacoes,
        @Size(max = 5000, message = "Use no máximo {max} caracteres.") String observacoesCombinado,
        @PositiveOrZero(message = "A versão não pode ser negativa.") Long versao,
        Boolean encerrarVinculosFuturos,
        @PositiveOrZero Long revisao,
        Boolean registrarEvolucaoNivel,
        @Size(max = 500, message = "Use no máximo {max} caracteres.") String observacaoNivel
) {
    public DadosAluno {
        nome = limpar(nome);
        observacaoNivel = limpar(observacaoNivel);
        whatsapp = limpar(whatsapp);
        email = limpar(email);
        objetivo = limpar(objetivo);
        observacoes = limpar(observacoes);
        observacoesCombinado = limpar(observacoesCombinado);
    }

    private static String limpar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    @AssertTrue(message = "Informe WhatsApp ou e-mail.")
    public boolean isContato() {
        return whatsapp != null || email != null;
    }
}

