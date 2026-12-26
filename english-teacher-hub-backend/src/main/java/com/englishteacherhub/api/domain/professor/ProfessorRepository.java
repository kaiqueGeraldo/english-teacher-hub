package com.englishteacherhub.api.domain.professor;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProfessorRepository extends JpaRepository<Professor, Long> {
    @Modifying
    @Query(value = "insert into professor (id, email, senha_hash) values (1, ?1, ?2) on conflict (id) do nothing",
            nativeQuery = true)
    void provisionar(String email, String hash);
}
