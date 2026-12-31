package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.aluno.Aluno;
import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;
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

    public Agenda travar() { return em.find(Agenda.class, professorId(), LockModeType.PESSIMISTIC_WRITE); }
    public long revisao() { return em.find(Agenda.class, professorId()).getRevisao(); }
    public void inserir(Object entidade) { em.persist(entidade); }
    public void sincronizar() { em.flush(); }

    private <T> TypedQuery<T> consulta(String jpql, Class<T> tipo) {
        return em.createQuery(jpql, tipo).setParameter("professor", professorId());
    }

    public <T> T obter(Class<T> tipo, UUID id) {
        String filtro = tipo == Planejamento.class || tipo == Registro.class
                ? "sessaoId = :id and sessaoId in (select id from Sessao where professorId = :professor)"
                : "id = :id and professorId = :professor";
        return consulta("from " + tipo.getSimpleName() + " where " + filtro, tipo)
                .setParameter("id", id).getSingleResultOrNull();
    }

    public Grade vigente(LocalDate data) {
        return consulta("from Grade where professorId = :professor and vigenteDesde <= :data order by vigenteDesde desc", Grade.class)
                .setParameter("data", data).setMaxResults(1).getSingleResultOrNull();
    }

    public List<Grade> grades() {
        return consulta("from Grade where professorId = :professor order by vigenteDesde", Grade.class).getResultList();
    }

    public List<Faixa> faixas(List<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return consulta("from Faixa where gradeId in (select id from Grade where professorId = :professor and id in :ids) order by gradeId, diaSemana, inicio", Faixa.class)
                .setParameter("ids", ids).getResultList();
    }

    public void limparFaixas(UUID id) {
        em.createQuery("delete from Faixa where gradeId = :id and gradeId in (select id from Grade where professorId = :professor)")
                .setParameter("professor", professorId()).setParameter("id", id).executeUpdate();
    }

    public List<Recorrencia> vigentes(UUID aluno, LocalDate desde, LocalDate ate) {
        var consulta = consulta("""
                from Recorrencia where professorId = :professor and (ateExclusivo is null or ateExclusivo > :desde)
                """ + (ate == null ? "" : " and desde < :ate") + (aluno == null ? "" : " and alunoId = :aluno")
                + " order by desde, diaSemana, inicio", Recorrencia.class).setParameter("desde", desde);
        if (ate != null) consulta.setParameter("ate", ate);
        if (aluno != null) consulta.setParameter("aluno", aluno);
        return consulta.getResultList();
    }

    public List<Recorrencia> regras(UUID aluno) {
        var consulta = consulta("from Recorrencia where professorId = :professor" + (aluno == null ? "" : " and alunoId = :id")
                + " order by desde, diaSemana, inicio", Recorrencia.class);
        if (aluno != null) consulta.setParameter("id", aluno);
        return consulta.getResultList();
    }

    public List<Sessao> sessoes(LocalDate desde, LocalDate ate) {
        var consulta = consulta("from Sessao where professorId = :professor and data >= :desde" +
                (ate == null ? "" : " and data < :ate") + " order by data, inicio", Sessao.class)
                .setParameter("desde", desde);
        if (ate != null) consulta.setParameter("ate", ate);
        return consulta.getResultList();
    }

    public List<Sessao> ocupantesDaRegra(UUID regra, LocalDate desde, LocalDate ate) {
        var query = consulta("""
                from Sessao where professorId = :professor and recorrenciaId = :regra
                and status in :estados and data >= :desde
                """ + (ate == null ? "" : " and data < :ate") + " order by data", Sessao.class)
                .setParameter("regra", regra).setParameter("desde", desde)
                .setParameter("estados", List.of(Estado.AGENDADA, Estado.REALIZADA));
        if (ate != null) query.setParameter("ate", ate);
        return query.getResultList();
    }

    public List<Sessao> proximas(LocalDate desde, int limite) {
        return consulta("""
                from Sessao where professorId = :professor and data >= :desde and status = :estado order by data, inicio
                """, Sessao.class).setParameter("desde", desde).setParameter("estado", Estado.AGENDADA)
                .setMaxResults(limite).getResultList();
    }

    public record Raiz(UUID recorrenciaId, LocalDate data) {}

    public Sessao raiz(UUID regra, LocalDate data) {
        return consulta("from Sessao where professorId = :professor and recorrenciaId = :id and data = :data", Sessao.class)
                .setParameter("id", regra).setParameter("data", data).getSingleResultOrNull();
    }

    public UUID destino(UUID origem) {
        return consulta("select id from Sessao where professorId = :professor and remarcadaDeId = :id", UUID.class)
                .setParameter("id", origem).getSingleResultOrNull();
    }

    public boolean temSessoes(UUID aluno, LocalDateTime desde) {
        var consulta = consulta("select id from Sessao where professorId = :professor and alunoId = :id" +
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
            consulta("from Aluno where professorId = :professor and id in :ids", Aluno.class)
                    .setParameter("ids", ids).getResultList().forEach(a -> mapa.put(a.getId(), a));
        return mapa;
    }

    public Sessao proximaAgendada(UUID aluno, LocalDateTime agora) {
        return consulta("""
                from Sessao where professorId = :professor and alunoId = :id and status = :estado
                and (data > :dia or (data = :dia and inicio > :hora)) order by data, inicio
                """, Sessao.class).setParameter("id", aluno).setParameter("estado", Estado.AGENDADA)
                .setParameter("dia", agora.toLocalDate()).setParameter("hora", agora.toLocalTime())
                .setMaxResults(1).getSingleResultOrNull();
    }

    public Set<Raiz> suprimidas(UUID aluno, LocalDate desde) {
        var consulta = consulta("""
                select recorrenciaId, data from Sessao where professorId = :professor
                and recorrenciaId is not null and data >= :desde and status in :estados
                """ + (aluno == null ? "" : " and alunoId = :aluno"), Raiz.class)
                .setParameter("desde", desde)
                .setParameter("estados", List.of(Estado.CANCELADA, Estado.REMARCADA));
        if (aluno != null) consulta.setParameter("aluno", aluno);
        return new HashSet<>(consulta.getResultList());
    }

    public Set<Raiz> raizes(UUID aluno, LocalDate desde, LocalDate ate) {
        var consulta = consulta("""
                select recorrenciaId, data from Sessao where professorId = :professor and recorrenciaId is not null and data >= :desde
                """ + (ate == null ? "" : " and data <= :ate") + (aluno == null ? "" : " and alunoId = :id"), Raiz.class)
                .setParameter("desde", desde);
        if (aluno != null) consulta.setParameter("id", aluno);
        if (ate != null) consulta.setParameter("ate", ate);
        return new HashSet<>(consulta.getResultList());
    }

    public List<Sessao> futuras(UUID aluno, LocalDateTime agora) {
        return consulta("""
                from Sessao where professorId = :professor and alunoId = :id and (data > :dia or (data = :dia and inicio > :hora))
                order by data, inicio
                """, Sessao.class).setParameter("id", aluno).setParameter("dia", agora.toLocalDate())
                .setParameter("hora", agora.toLocalTime()).getResultList();
    }

    public List<Sessao> comDificuldade(UUID aluno) {
        return consulta("""
                select s from Sessao s join Registro r on r.sessaoId = s.id
                where s.professorId = :professor and s.alunoId = :id and r.dificuldades is not null
                order by s.data desc, s.inicio desc
                """, Sessao.class).setParameter("id", aluno).setMaxResults(3).getResultList();
    }

    public Map<UUID, Registro> registros(Collection<UUID> ids) {
        var mapa = new HashMap<UUID, Registro>();
        if (!ids.isEmpty())
            consulta("from Registro r left join fetch r.categorias where r.sessaoId in (select id from Sessao where professorId = :professor and id in :ids)", Registro.class)
                    .setParameter("ids", ids).getResultList().forEach(r -> mapa.put(r.getSessaoId(), r));
        return mapa;
    }

    public Map<UUID, Planejamento> planos(Collection<UUID> ids) {
        var mapa = new HashMap<UUID, Planejamento>();
        if (!ids.isEmpty())
            consulta("from Planejamento where sessaoId in (select id from Sessao where professorId = :professor and id in :ids)", Planejamento.class)
                    .setParameter("ids", ids).getResultList().forEach(p -> mapa.put(p.getSessaoId(), p));
        return mapa;
    }

    public Set<UUID> planejadas(List<Sessao> aulas) {
        var ids = aulas.stream().map(Sessao::getId).toList();
        if (ids.isEmpty()) return Set.of();
        return new HashSet<>(consulta("select sessaoId from Planejamento where sessaoId in (select id from Sessao where professorId = :professor and id in :ids)", UUID.class)
                .setParameter("ids", ids).getResultList());
    }
}
