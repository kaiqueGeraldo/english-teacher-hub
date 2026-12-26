package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import jakarta.persistence.*;
import java.util.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Planejamento {
    @Id
    @Column(name = "sessao_id", nullable = false)
    private UUID sessaoId;
    @Column(columnDefinition = "text", nullable = false)
    private String tema;
    @Column(columnDefinition = "text", nullable = true)
    private String materiais;
    @Column(columnDefinition = "text", nullable = true)
    private String tarefa;

    public Planejamento(UUID sessaoId) { this.sessaoId = sessaoId; }

    public void atualizar(Plano dados) {
        tema = dados.tema();
        materiais = dados.materiais();
        tarefa = dados.tarefa();
    }

    public Plano dados() {
        return new Plano(tema, materiais, tarefa);
    }
}
