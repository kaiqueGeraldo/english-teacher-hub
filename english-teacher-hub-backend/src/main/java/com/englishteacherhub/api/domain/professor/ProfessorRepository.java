package com.englishteacherhub.api.domain.professor;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ProfessorRepository extends JpaRepository<Professor, UUID> {
    boolean existsByPapel(Papel papel);

    @Query("from Professor where lower(email) = lower(:email)")
    Optional<Professor> porEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("from Professor where id = :id")
    Optional<Professor> travar(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("from Professor where papel = com.englishteacherhub.api.domain.professor.Papel.ADMIN and ativo = true order by id")
    List<Professor> administradoresAtivos();

    @Query("""
            select new com.englishteacherhub.api.domain.professor.DadosConta$Resumo(
                p.id, p.nome, p.email, p.papel, p.ativo, p.precisaTrocarSenha, p.criadoEm, count(a.id),
                p.plano, p.valorMensal, p.proximoVencimento, p.ultimoPagamentoEm, p.observacaoCobranca,
                p.pagamentoId, p.vencimentoAnterior)
            from Professor p left join Aluno a on a.professorId = p.id
            where (:papel is null or p.papel = :papel) and (:ativo is null or p.ativo = :ativo)
              and (locate(lower(:busca), lower(p.nome)) > 0 or locate(lower(:busca), lower(p.email)) > 0)
            group by p.id, p.nome, p.email, p.papel, p.ativo, p.precisaTrocarSenha, p.criadoEm,
                p.plano, p.valorMensal, p.proximoVencimento, p.ultimoPagamentoEm, p.observacaoCobranca,
                p.pagamentoId, p.vencimentoAnterior
            order by p.nome, p.id
            """)
    List<DadosConta.Resumo> listar(Papel papel, Boolean ativo, String busca);

    @Modifying
    @Query(value = """
            insert into professor (nome, email, senha_hash, papel, precisa_trocar_senha, plano)
            values ('Administrador', ?1, ?2, 'ADMIN', true, 'ISENTO') on conflict do nothing
            """, nativeQuery = true)
    void provisionar(String email, String hash);
}
