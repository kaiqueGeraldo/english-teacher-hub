package com.englishteacherhub.api.domain.agenda;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AgendaRepository {
    private final EntityManager em;

    public Agenda travar() { return em.find(Agenda.class, 1L, LockModeType.PESSIMISTIC_WRITE); }
    public long revisao() { return em.find(Agenda.class, 1L).getRevisao(); }
    public void inserir(Object entidade) { em.persist(entidade); }
    public void sincronizar() { em.flush(); }
    public <T> T obter(Class<T> tipo, UUID id) { return em.find(tipo, id); }

    public List<Grade> grades() {
        return em.createQuery("from Grade order by vigenteDesde", Grade.class).getResultList();
    }

    public List<Faixa> faixas(UUID id) {
        return em.createQuery("from Faixa where gradeId = :id order by diaSemana, inicio", Faixa.class)
                .setParameter("id", id).getResultList();
    }

    public void limparFaixas(UUID id) {
        em.createQuery("delete from Faixa where gradeId = :id").setParameter("id", id).executeUpdate();
    }

    public List<Recorrencia> regras(UUID aluno) {
        var consulta = em.createQuery("from Recorrencia" + (aluno == null ? "" : " where alunoId = :id")
                + " order by desde, diaSemana, inicio", Recorrencia.class);
        if (aluno != null) consulta.setParameter("id", aluno);
        return consulta.getResultList();
    }

    public List<Sessao> sessoes(LocalDate desde, LocalDate ate) {
        var consulta = em.createQuery("from Sessao where data >= :desde" +
                (ate == null ? "" : " and data < :ate") + " order by data, inicio", Sessao.class)
                .setParameter("desde", desde);
        if (ate != null) consulta.setParameter("ate", ate);
        return consulta.getResultList();
    }

    public Sessao raiz(UUID regra, LocalDate data) {
        return em.createQuery("from Sessao where recorrenciaId = :id and data = :data", Sessao.class)
                .setParameter("id", regra).setParameter("data", data).getSingleResultOrNull();
    }

    public UUID destino(UUID origem) {
        return em.createQuery("select id from Sessao where remarcadaDeId = :id", UUID.class)
                .setParameter("id", origem).getSingleResultOrNull();
    }

    public boolean temSessoes(UUID aluno, LocalDateTime desde) {
        var consulta = em.createQuery("select id from Sessao where alunoId = :id" +
                (desde == null ? "" : " and (data > :dia or (data = :dia and inicio >= :hora)) and status = :estado"), UUID.class)
                .setParameter("id", aluno).setMaxResults(1);
        if (desde != null) consulta.setParameter("dia", desde.toLocalDate())
                .setParameter("hora", desde.toLocalTime()).setParameter("estado", Estado.AGENDADA);
        return !consulta.getResultList().isEmpty();
    }
}
