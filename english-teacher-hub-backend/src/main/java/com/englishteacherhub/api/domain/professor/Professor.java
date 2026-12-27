package com.englishteacherhub.api.domain.professor;

import jakarta.persistence.*;
import java.time.Instant;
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

    public Professor(String nome, String email, String hash, Papel papel) {
        this.nome = nome;
        this.email = email;
        this.papel = papel;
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
