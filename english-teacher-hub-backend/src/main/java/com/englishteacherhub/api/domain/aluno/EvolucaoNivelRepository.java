package com.englishteacherhub.api.domain.aluno;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;

public interface EvolucaoNivelRepository extends JpaRepository<EvolucaoNivel, UUID> {
    record Marco(UUID id, Nivel nivelAnterior, Nivel nivelNovo, LocalDate dataMudanca, String observacao) {}

    List<Marco> findByAlunoIdOrderByDataMudancaDescCriadoEmDesc(UUID alunoId);

    @Modifying
    @Query("delete from EvolucaoNivel e where e.alunoId = :alunoId and e.id = :evolucaoId")
    int excluir(UUID alunoId, UUID evolucaoId);
}
