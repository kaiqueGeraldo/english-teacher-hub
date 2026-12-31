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
        @Size(max = 500, message = "Use no máximo {max} caracteres.") String observacaoNivel,
        Boolean menorDeIdade,
        @Size(max = 120) String responsavelNome,
        @Size(max = 60) String responsavelParentesco,
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "Informe o WhatsApp com código do país.") @Size(max = 30) String responsavelWhatsapp,
        @Email(message = "E-mail inválido.") @Size(max = 160) String responsavelEmail
) {
    public DadosAluno {
        nome = limpar(nome);
        menorDeIdade = Boolean.TRUE.equals(menorDeIdade);
        responsavelNome = menorDeIdade ? limpar(responsavelNome) : null;
        responsavelParentesco = menorDeIdade ? limpar(responsavelParentesco) : null;
        responsavelWhatsapp = menorDeIdade ? limpar(responsavelWhatsapp) : null;
        responsavelEmail = menorDeIdade ? limpar(responsavelEmail) : null;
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
        return menorDeIdade || whatsapp != null || email != null;
    }

    @AssertTrue(message = "Informe o nome e um WhatsApp ou e-mail do responsável.")
    public boolean isContatoResponsavel() {
        return !menorDeIdade || responsavelNome != null && (responsavelWhatsapp != null || responsavelEmail != null);
    }
}

