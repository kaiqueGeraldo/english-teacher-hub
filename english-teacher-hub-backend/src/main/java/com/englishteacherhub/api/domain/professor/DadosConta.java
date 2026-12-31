package com.englishteacherhub.api.domain.professor;

import jakarta.validation.constraints.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.UUID;

public final class DadosConta {
    private DadosConta() {}

    public record Identidade(UUID id, String nome, String email, Papel papel, boolean precisaTrocarSenha) {
        public Identidade(Professor conta) {
            this(conta.getId(), conta.getNome(), conta.getEmail(), conta.getPapel(), conta.isPrecisaTrocarSenha());
        }
    }

    public record Resumo(UUID id, String nome, String email, Papel papel, boolean ativo,
                         boolean precisaTrocarSenha, Instant criadoEm, long totalAlunos,
                         Plano plano, BigDecimal valorMensal, LocalDate proximoVencimento,
                         Instant ultimoPagamentoEm, String observacaoCobranca, UUID pagamentoId, LocalDate vencimentoAnterior) {
        public Plano.Situacao getSituacaoCobranca() {
            return plano.situacao(proximoVencimento, Plano.hoje(Instant.now()));
        }

        public LocalDate getVencimentoSugerido() {
            return Plano.avancar(proximoVencimento, Plano.hoje(Instant.now()));
        }
    }

    public record Assinatura(@NotNull Plano plano, @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal valorMensal,
                             LocalDate proximoVencimento, @Size(max = 300) String observacaoCobranca) {}

    public record Pagamento(LocalDate proximoVencimento) {}

    public record ReversaoPagamento(@NotNull UUID pagamentoId) {}

    public record Cadastro(@NotBlank @Size(max = 120) String nome,
                           @NotBlank @Email @Size(max = 254) String email,
                           @NotBlank @Size(min = 8) String senhaTemporaria, Papel papel,
                           Plano plano, @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal valorMensal,
                           LocalDate proximoVencimento, @Size(max = 300) String observacaoCobranca) {
        public Cadastro {
            if (papel == null) papel = Papel.PROFESSOR;
            if (plano == null) plano = Plano.PADRAO;
        }
        @Override public String toString() { return "Cadastro[oculto]"; }
    }

    public record Status(@NotNull Boolean ativo) {}

    public record Redefinicao(@NotBlank @Size(min = 8) String senhaTemporaria) {
        @Override public String toString() { return "Redefinicao[oculto]"; }
    }

    public record Troca(@NotBlank String senhaAtual, @NotBlank @Size(min = 8) String novaSenha) {
        @Override public String toString() { return "Troca[oculto]"; }
    }
}
