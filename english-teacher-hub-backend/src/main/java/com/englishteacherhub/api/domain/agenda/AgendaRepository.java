package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.aluno.Aluno;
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

    public Grade vigente(LocalDate data) {
        return em.createQuery("from Grade where vigenteDesde <= :data order by vigenteDesde desc", Grade.class)
                .setParameter("data", data).setMaxResults(1).getSingleResultOrNull();
    }

    public List<Grade> grades() {
        return em.createQuery("from Grade order by vigenteDesde", Grade.class).getResultList();
    }

    public List<Faixa> faixas(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return em.createQuery("from Faixa where gradeId in :ids order by gradeId, diaSemana, inicio", Faixa.class)
                .setParameter("ids", ids).getResultList();
    }

    public void limparFaixas(UUID id) {
        em.createQuery("delete from Faixa where gradeId = :id").setParameter("id", id).executeUpdate();
    }

    public List<Recorrencia> vigentes(UUID aluno, LocalDate desde, LocalDate ate) {
        var consulta = em.createQuery("""
                from Recorrencia where (ateExclusivo is null or ateExclusivo > :desde)
                """ + (ate == null ? "" : " and desde < :ate") + (aluno == null ? "" : " and alunoId = :aluno")
                + " order by desde, diaSemana, inicio", Recorrencia.class).setParameter("desde", desde);
        if (ate != null) consulta.setParameter("ate", ate);
        if (aluno != null) consulta.setParameter("aluno", aluno);
        return consulta.getResultList();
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

    public List<Sessao> proximas(LocalDate desde, int limite) {
        return em.createQuery("""
                from Sessao where data >= :desde and status = :estado order by data, inicio
                """, Sessao.class).setParameter("desde", desde).setParameter("estado", Estado.AGENDADA)
                .setMaxResults(limite).getResultList();
    }

    public record Raiz(UUID recorrenciaId, LocalDate data) {}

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

    public void remover(Object entidade) { em.remove(entidade); }

    public Map<UUID, Aluno> alunos(Set<UUID> ids) {
        var mapa = new HashMap<UUID, Aluno>();
        if (!ids.isEmpty())
            em.createQuery("from Aluno where id in :ids", Aluno.class)
                    .setParameter("ids", ids).getResultList().forEach(a -> mapa.put(a.getId(), a));
        return mapa;
    }

    public Sessao proximaAgendada(UUID aluno, LocalDateTime agora) {
        return em.createQuery("""
                from Sessao where alunoId = :id and status = :estado
                and (data > :dia or (data = :dia and inicio > :hora)) order by data, inicio
                """, Sessao.class).setParameter("id", aluno).setParameter("estado", Estado.AGENDADA)
                .setParameter("dia", agora.toLocalDate()).setParameter("hora", agora.toLocalTime())
                .setMaxResults(1).getSingleResultOrNull();
    }

    public Set<Raiz> raizes(UUID aluno, LocalDate desde, LocalDate ate) {
        var consulta = em.createQuery("""
                select recorrenciaId, data from Sessao where recorrenciaId is not null and data >= :desde
                """ + (ate == null ? "" : " and data <= :ate") + (aluno == null ? "" : " and alunoId = :id"), Raiz.class)
                .setParameter("desde", desde);
        if (aluno != null) consulta.setParameter("id", aluno);
        if (ate != null) consulta.setParameter("ate", ate);
        return new HashSet<>(consulta.getResultList());
    }

    public List<Sessao> futuras(UUID aluno, LocalDateTime agora) {
        return em.createQuery("""
                from Sessao where alunoId = :id and (data > :dia or (data = :dia and inicio > :hora))
                order by data, inicio
                """, Sessao.class).setParameter("id", aluno).setParameter("dia", agora.toLocalDate())
                .setParameter("hora", agora.toLocalTime()).getResultList();
    }

    public List<Sessao> comDificuldade(UUID aluno) {
        return em.createQuery("""
                select s from Sessao s join Registro r on r.sessaoId = s.id
                where s.alunoId = :id and r.dificuldades is not null
                order by s.data desc, s.inicio desc
                """, Sessao.class).setParameter("id", aluno).setMaxResults(3).getResultList();
    }

    public Map<UUID, Registro> registros(Collection<UUID> ids) {
        var mapa = new HashMap<UUID, Registro>();
        if (!ids.isEmpty())
            em.createQuery("from Registro r left join fetch r.categorias where r.sessaoId in :ids", Registro.class)
                    .setParameter("ids", ids).getResultList().forEach(r -> mapa.put(r.getSessaoId(), r));
        return mapa;
    }

    public Map<UUID, Planejamento> planos(Collection<UUID> ids) {
        var mapa = new HashMap<UUID, Planejamento>();
        if (!ids.isEmpty())
            em.createQuery("from Planejamento where sessaoId in :ids", Planejamento.class)
                    .setParameter("ids", ids).getResultList().forEach(p -> mapa.put(p.getSessaoId(), p));
        return mapa;
    }

    public Set<UUID> planejadas(List<Sessao> aulas) {
        var ids = aulas.stream().map(Sessao::getId).toList();
        if (ids.isEmpty()) return Set.of();
        return new HashSet<>(em.createQuery("select sessaoId from Planejamento where sessaoId in :ids", UUID.class)
                .setParameter("ids", ids).getResultList());
    }
}
