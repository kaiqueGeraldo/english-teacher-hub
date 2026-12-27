package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class HistoricoRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public record Linha(Sessao aula, UUID destino) {}
    public record Pagina(List<Linha> itens, long total) {}

    // Uma série semanal por vigência. Qualquer raiz materializada suprime a projeção.
    private static final String PROJECAO = """
            with aulas as (
                select aluno_id, id, data, inicio, fim, status, recorrencia_id, remarcada_de_id, motivo
                from sessao where professor_id = :professor and %s
                union all
                select r.aluno_id, null, r.desde + n, r.inicio, r.fim, 'AGENDADA', r.id, null, null
                from recorrencia r
                cross join lateral generate_series(
                    (r.dia_semana - cast(extract(isodow from r.desde) as integer) + 7) %% 7,
                    least(cast(:dia as date), r.ate_exclusivo - 1) - r.desde, 7) serie(n)
                where r.professor_id = :professor and %s and not exists (
                    select 1 from sessao s where s.professor_id = :professor and s.recorrencia_id = r.id and s.data = r.desde + n)
            ), visiveis as (
                select * from aulas
                where status <> 'AGENDADA' or data < :dia or (data = :dia and inicio <= :hora)
            )
            """;

    private static final String BASE = PROJECAO.formatted("aluno_id = :aluno", "r.aluno_id = :aluno");

    public record Pendencias(List<Sessao> itens, long total) {}

    public Pendencias pendencias(LocalDateTime agora) {
        return jdbc.query(PROJECAO.formatted("status = 'AGENDADA'", "r.desde <= :dia") + """
                select *, count(*) over () as total from visiveis
                order by data desc, inicio desc limit 10
                """, Map.of("professor", professorId(), "dia", agora.toLocalDate(), "hora", agora.toLocalTime()), rs -> {
            var itens = new ArrayList<Sessao>();
            long total = 0;
            while (rs.next()) {
                total = rs.getLong("total");
                itens.add(new Sessao(rs.getObject("id", UUID.class), rs.getObject("aluno_id", UUID.class),
                        rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                        rs.getObject("fim", LocalTime.class), Estado.AGENDADA,
                        rs.getObject("recorrencia_id", UUID.class), rs.getObject("remarcada_de_id", UUID.class), rs.getString("motivo")));
            }
            return new Pendencias(itens, total);
        });
    }

    public Pagina listar(UUID aluno, LocalDateTime agora, int page, int size, Estado status) {
        var consulta = BASE;
        var args = new HashMap<String, Object>(Map.of("professor", professorId(), "aluno", aluno, "dia", agora.toLocalDate(), "hora", agora.toLocalTime(),
                "limite", size, "offset", (long) page * size));
        if (status != null) {
            // Projeções são sempre AGENDADA. Evita gerar séries ao filtrar por estados terminais.
            consulta = PROJECAO.formatted("aluno_id = :aluno and status = :status",
                    status == Estado.AGENDADA ? "r.aluno_id = :aluno" : "false");
            args.put("status", status.name());
        }
        var pagina = jdbc.query(consulta + """
                select p.*, d.id as destino from (
                    select *, count(*) over () as total from visiveis
                    order by data desc, inicio desc, id, recorrencia_id
                    limit :limite offset :offset
                ) p left join sessao d on d.professor_id = :professor and d.remarcada_de_id = p.id
                order by p.data desc, p.inicio desc, p.id, p.recorrencia_id
                """, args, rs -> {
            var itens = new ArrayList<Linha>();
            long total = 0;
            while (rs.next()) {
                total = rs.getLong("total");
                itens.add(new Linha(new Sessao(rs.getObject("id", UUID.class), aluno,
                        rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                        rs.getObject("fim", LocalTime.class), Estado.valueOf(rs.getString("status")),
                        rs.getObject("recorrencia_id", UUID.class), rs.getObject("remarcada_de_id", UUID.class), rs.getString("motivo")),
                        rs.getObject("destino", UUID.class)));
            }
            return new Pagina(itens, total);
        });
        if (page == 0 || !pagina.itens().isEmpty()) return pagina;
        // Offset além do fim não retorna linha para transportar a contagem.
        return new Pagina(List.of(), jdbc.queryForObject(consulta + "select count(*) from visiveis", args, Long.class));
    }

    public Contadores contadores(UUID aluno, LocalDateTime agora) {
        return jdbc.queryForObject(BASE + """
                select count(*) filter (where status = 'REALIZADA'),
                       count(*) filter (where status = 'AGENDADA'),
                       count(*) filter (where status = 'REMARCADA'),
                       count(*) filter (where status = 'CANCELADA') from visiveis
                """, Map.of("professor", professorId(), "aluno", aluno, "dia", agora.toLocalDate(), "hora", agora.toLocalTime()),
                (rs, i) -> new Contadores(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)));
    }

    // A primeira chave é o id da origem imediata, inclusive para destinos ainda sem flush.
    public Map<UUID, List<Origem>> origensResumidas(Collection<Sessao> aulas) {
        return origens(aulas, false);
    }

    public Map<UUID, List<Origem>> origens(Collection<Sessao> aulas) {
        return origens(aulas, true);
    }

    private Map<UUID, List<Origem>> origens(Collection<Sessao> aulas, boolean incluirMotivo) {
        var ids = aulas.stream().map(Sessao::getRemarcadaDeId).filter(Objects::nonNull).distinct().toList();
        var mapa = new HashMap<UUID, List<Origem>>();
        if (ids.isEmpty()) return mapa;
        jdbc.query("""
                with recursive caminho(chave, anterior, data, inicio, fim, motivo, nivel) as (
                    select id, remarcada_de_id, data, inicio, fim, motivo, 1 from sessao where professor_id = :professor and id in (:ids)
                    union all
                    select c.chave, s.remarcada_de_id, s.data, s.inicio, s.fim, s.motivo, c.nivel + 1
                    from caminho c join sessao s on s.professor_id = :professor and s.id = c.anterior
                )
                select chave, data, inicio, fim, motivo from caminho order by nivel
                """, Map.of("professor", professorId(), "ids", ids), rs -> {
            mapa.computeIfAbsent(rs.getObject("chave", UUID.class), k -> new ArrayList<>())
                    .add(new Origem(rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                            rs.getObject("fim", LocalTime.class), incluirMotivo ? rs.getString("motivo") : null));
        });
        return mapa;
    }
}
