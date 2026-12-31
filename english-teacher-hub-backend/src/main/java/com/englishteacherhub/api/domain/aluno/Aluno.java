package com.englishteacherhub.api.domain.aluno;

import com.englishteacherhub.api.domain.DoProfessor;
import jakarta.persistence.*;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Aluno extends DoProfessor {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 30)
    private String whatsapp;

    @Column(length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 2)
    private Nivel nivel;

    @Column(nullable = false, length = 1000)
    private String objetivo;

    @Column(nullable = false, length = 7)
    private String cor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatusAluno status;

    @Column(length = 5000)
    private String observacoes;

    @Column(name = "observacoes_combinado", length = 5000)
    private String observacoesCombinado;

    @Column(name = "menor_de_idade", nullable = false)
    private boolean menorDeIdade;

    @Column(name = "responsavel_nome", length = 120)
    private String responsavelNome;

    @Column(name = "responsavel_parentesco", length = 60)
    private String responsavelParentesco;

    @Column(name = "responsavel_whatsapp", length = 30)
    private String responsavelWhatsapp;

    @Column(name = "responsavel_email", length = 160)
    private String responsavelEmail;

    @Version
    @Column(nullable = false)
    private Long versao;

    public Aluno(DadosAluno dados) {
        atualizar(dados);
    }

    public void atualizar(DadosAluno dados) {
        nome = dados.nome();
        menorDeIdade = dados.menorDeIdade();
        responsavelNome = dados.responsavelNome();
        responsavelParentesco = dados.responsavelParentesco();
        responsavelWhatsapp = dados.responsavelWhatsapp();
        responsavelEmail = dados.responsavelEmail();
        whatsapp = dados.whatsapp();
        email = dados.email();
        nivel = dados.nivel();
        objetivo = dados.objetivo();
        cor = dados.cor();
        status = dados.status();
        observacoes = dados.observacoes();
        observacoesCombinado = dados.observacoesCombinado();
    }
}
