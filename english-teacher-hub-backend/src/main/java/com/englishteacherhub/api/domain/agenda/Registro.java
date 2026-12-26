package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import jakarta.persistence.*;
import java.util.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Registro {
    @Id
    @Column(name = "sessao_id", nullable = false)
    private UUID sessaoId;
    @Column(columnDefinition = "text", nullable = false)
    private String resumo;
    @Column(columnDefinition = "text", nullable = true)
    private String avancos;
    @Column(columnDefinition = "text", nullable = true)
    private String dificuldades;

    @ElementCollection
    @CollectionTable(name = "registro_categoria", joinColumns = @JoinColumn(name = "sessao_id", nullable = false))
    @Enumerated(EnumType.STRING)
    @Column(name = "categoria", nullable = false, length = 13)
    private Set<Categoria> categorias = new HashSet<>();

    public Registro(UUID sessaoId) { this.sessaoId = sessaoId; }

    public void atualizar(Relato dados) {
        resumo = dados.resumo();
        avancos = dados.avancos();
        dificuldades = dados.dificuldades();
        categorias.clear();
        categorias.addAll(dados.categorias());
    }

    public Relato dados() {
        return new Relato(resumo, avancos, dificuldades, categorias.stream().sorted().toList());
    }
}
