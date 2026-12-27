package com.englishteacherhub.api.domain.aluno;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;

public interface EvolucaoNivelRepository extends org.springframework.data.repository.Repository<EvolucaoNivel, UUID> {
    EvolucaoNivel save(EvolucaoNivel evolucao);
    record Marco(UUID id, Nivel nivelAnterior, Nivel nivelNovo, LocalDate dataMudanca, String observacao) {}

    @Query("""
            select new com.englishteacherhub.api.domain.aluno.EvolucaoNivelRepository$Marco(
                   e.id, e.nivelAnterior, e.nivelNovo, e.dataMudanca, e.observacao)
            from EvolucaoNivel e join Aluno a on a.id = e.alunoId
            where a.professorId = :professorId and a.id = :alunoId
            order by e.dataMudanca desc, e.criadoEm desc
            """)
    List<Marco> listar(UUID professorId, UUID alunoId);

    @Modifying
    @Query("delete from EvolucaoNivel e where e.alunoId = :alunoId and e.id = :evolucaoId " +
            "and e.alunoId in (select id from Aluno where professorId = :professorId)")
    int excluir(UUID professorId, UUID alunoId, UUID evolucaoId);
}
