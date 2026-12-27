package com.englishteacherhub.api.domain.aluno;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "evolucao_nivel")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EvolucaoNivel {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(name = "aluno_id", nullable = false)
    private UUID alunoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "nivel_anterior", nullable = false, length = 2)
    private Nivel nivelAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "nivel_novo", nullable = false, length = 2)
    private Nivel nivelNovo;

    @Column(name = "data_mudanca", nullable = false)
    private LocalDate dataMudanca;

    @Column(length = 500)
    private String observacao;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    public EvolucaoNivel(UUID alunoId, Nivel anterior, Nivel novo, String observacao, Instant instante) {
        if (anterior == novo) throw new IllegalArgumentException("Os níveis devem ser diferentes.");
        this.alunoId = alunoId;
        nivelAnterior = anterior;
        nivelNovo = novo;
        this.observacao = observacao;
        criadoEm = instante;
        dataMudanca = instante.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
    }
}
