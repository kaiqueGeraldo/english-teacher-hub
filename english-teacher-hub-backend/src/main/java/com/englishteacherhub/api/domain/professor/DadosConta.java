package com.englishteacherhub.api.domain.professor;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class DadosConta {
    private DadosConta() {}

    public record Identidade(UUID id, String nome, String email, Papel papel, boolean precisaTrocarSenha) {
        public Identidade(Professor conta) {
            this(conta.getId(), conta.getNome(), conta.getEmail(), conta.getPapel(), conta.isPrecisaTrocarSenha());
        }
    }

    public record Resumo(UUID id, String nome, String email, Papel papel, boolean ativo,
                         boolean precisaTrocarSenha, Instant criadoEm, long totalAlunos) {}

    public record Cadastro(@NotBlank @Size(max = 120) String nome,
                           @NotBlank @Email @Size(max = 254) String email,
                           @NotBlank @Size(min = 8) String senhaTemporaria, Papel papel) {
        public Cadastro {
            if (papel == null) papel = Papel.PROFESSOR;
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
