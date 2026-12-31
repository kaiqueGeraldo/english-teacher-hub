package com.englishteacherhub.api.domain.aluno;

import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

public interface AlunoRepository extends Repository<Aluno, UUID> {
    @org.springframework.data.jpa.repository.Query(value = """
            select exists(select 1 from aluno_documento where professor_id = :professor and aluno_id = :aluno)
            """, nativeQuery = true)
    boolean possuiDocumentos(UUID professor, UUID aluno);

    Aluno save(Aluno aluno);
    void flush();
    void delete(Aluno aluno);

    Optional<Aluno> findByProfessorIdAndId(UUID professorId, UUID id);
    default Optional<Aluno> consultar(UUID id) { return findByProfessorIdAndId(professorId(), id); }

    long countByProfessorIdAndStatus(UUID professorId, StatusAluno status);
    default long contar(StatusAluno status) { return countByProfessorIdAndStatus(professorId(), status); }

    Page<Aluno> findByProfessorIdAndNomeContainingIgnoreCase(UUID professorId, String nome, Pageable pagina);
    Page<Aluno> findByProfessorIdAndNomeContainingIgnoreCaseAndStatus(UUID professorId, String nome, StatusAluno status, Pageable pagina);
}
