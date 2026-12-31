package com.englishteacherhub.api.domain.professor;

import jakarta.persistence.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Professor {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 60)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Papel papel;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "precisa_trocar_senha", nullable = false)
    private boolean precisaTrocarSenha;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm = Instant.now();

    @Column(name = "atualizado_em", nullable = false)
    private Instant atualizadoEm = criadoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Plano plano;

    @Column(name = "valor_mensal", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorMensal;

    @Column(name = "proximo_vencimento")
    private LocalDate proximoVencimento;

    @Column(name = "ultimo_pagamento_em")
    private Instant ultimoPagamentoEm;

    @Column(name = "pagamento_id")
    private UUID pagamentoId;

    @Column(name = "vencimento_anterior")
    private LocalDate vencimentoAnterior;

    @Column(name = "pagamento_anterior_em")
    private Instant pagamentoAnteriorEm;

    @Column(name = "observacao_cobranca", length = 300)
    private String observacaoCobranca;

    public void assinar(Plano plano, BigDecimal valor, LocalDate vencimento, String observacao) {
        limparReversao();
        this.plano = papel == Papel.ADMIN ? Plano.ISENTO : plano;
        valorMensal = this.plano.valor(valor);
        proximoVencimento = this.plano == Plano.ISENTO ? null : vencimento;
        observacaoCobranca = observacao == null || observacao.isBlank() ? null : observacao.strip();
        atualizadoEm = Instant.now();
    }

    public void registrarPagamento(LocalDate vencimento, Instant agora) {
        pagamentoId = UUID.randomUUID();
        vencimentoAnterior = proximoVencimento;
        pagamentoAnteriorEm = ultimoPagamentoEm;
        ultimoPagamentoEm = atualizadoEm = agora;
        proximoVencimento = vencimento != null ? vencimento : Plano.avancar(proximoVencimento, Plano.hoje(agora));
    }

    public boolean desfazerPagamento(UUID esperado) {
        if (pagamentoId == null || !pagamentoId.equals(esperado)) return false;
        proximoVencimento = vencimentoAnterior;
        ultimoPagamentoEm = pagamentoAnteriorEm;
        atualizadoEm = Instant.now();
        limparReversao();
        return true;
    }

    private void limparReversao() {
        pagamentoId = null;
        vencimentoAnterior = null;
        pagamentoAnteriorEm = null;
    }

    public Professor(String nome, String email, String hash, Papel papel) {
        this.nome = nome;
        this.email = email;
        this.papel = papel;
        assinar(Plano.PADRAO, null, null, null);
        senhaHash = hash;
        precisaTrocarSenha = true;
    }

    public void definirSenha(String hash, boolean temporaria) {
        senhaHash = hash;
        precisaTrocarSenha = temporaria;
        atualizadoEm = Instant.now();
    }

    public void definirAtivo(boolean valor) {
        ativo = valor;
        atualizadoEm = Instant.now();
    }
}
