package com.englishteacherhub.api.domain.aluno;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlunoRepository extends JpaRepository<Aluno, UUID> {
    long countByStatus(StatusAluno status);
    Page<Aluno> findByNomeContainingIgnoreCase(String nome, Pageable pagina);
    Page<Aluno> findByNomeContainingIgnoreCaseAndStatus(String nome, StatusAluno status, Pageable pagina);
}
