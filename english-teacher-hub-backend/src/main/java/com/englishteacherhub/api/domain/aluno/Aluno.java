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

    @Version
    @Column(nullable = false)
    private Long versao;

    public Aluno(DadosAluno dados) {
        atualizar(dados);
    }

    public void atualizar(DadosAluno dados) {
        nome = dados.nome();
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
