package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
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
                select aluno_id, id, data, inicio, fim, status, recorrencia_id, remarcada_de_id
                from sessao where %s
                union all
                select r.aluno_id, null, r.desde + n, r.inicio, r.fim, 'AGENDADA', r.id, null
                from recorrencia r
                cross join lateral generate_series(
                    (r.dia_semana - cast(extract(isodow from r.desde) as integer) + 7) %% 7,
                    least(cast(:dia as date), r.ate_exclusivo - 1) - r.desde, 7) serie(n)
                where %s and not exists (
                    select 1 from sessao s where s.recorrencia_id = r.id and s.data = r.desde + n)
            ), passadas as (
                select * from aulas where data < :dia or (data = :dia and inicio <= :hora)
            )
            """;

    private static final String BASE = PROJECAO.formatted("aluno_id = :aluno", "r.aluno_id = :aluno");

    public record Pendencias(List<Sessao> itens, long total) {}

    public Pendencias pendencias(LocalDateTime agora) {
        return jdbc.query(PROJECAO.formatted("status = 'AGENDADA'", "r.desde <= :dia") + """
                select *, count(*) over () as total from passadas
                order by data desc, inicio desc limit 10
                """, Map.of("dia", agora.toLocalDate(), "hora", agora.toLocalTime()), rs -> {
            var itens = new ArrayList<Sessao>();
            long total = 0;
            while (rs.next()) {
                total = rs.getLong("total");
                itens.add(new Sessao(rs.getObject("id", UUID.class), rs.getObject("aluno_id", UUID.class),
                        rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                        rs.getObject("fim", LocalTime.class), Estado.AGENDADA,
                        rs.getObject("recorrencia_id", UUID.class), rs.getObject("remarcada_de_id", UUID.class)));
            }
            return new Pendencias(itens, total);
        });
    }

    public Pagina listar(UUID aluno, LocalDateTime agora, int page, int size) {
        var args = Map.of("aluno", aluno, "dia", agora.toLocalDate(), "hora", agora.toLocalTime(),
                "limite", size, "offset", (long) page * size);
        var pagina = jdbc.query(BASE + """
                select p.*, d.id as destino from (
                    select *, count(*) over () as total from passadas
                    order by data desc, inicio desc, id, recorrencia_id
                    limit :limite offset :offset
                ) p left join sessao d on d.remarcada_de_id = p.id
                order by p.data desc, p.inicio desc, p.id, p.recorrencia_id
                """, args, rs -> {
            var itens = new ArrayList<Linha>();
            long total = 0;
            while (rs.next()) {
                total = rs.getLong("total");
                itens.add(new Linha(new Sessao(rs.getObject("id", UUID.class), aluno,
                        rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                        rs.getObject("fim", LocalTime.class), Estado.valueOf(rs.getString("status")),
                        rs.getObject("recorrencia_id", UUID.class), rs.getObject("remarcada_de_id", UUID.class)),
                        rs.getObject("destino", UUID.class)));
            }
            return new Pagina(itens, total);
        });
        if (page == 0 || !pagina.itens().isEmpty()) return pagina;
        // Offset além do fim não retorna linha para transportar a contagem.
        return new Pagina(List.of(), jdbc.queryForObject(BASE + "select count(*) from passadas", args, Long.class));
    }

    public Contadores contadores(UUID aluno, LocalDateTime agora) {
        return jdbc.queryForObject(BASE + """
                select count(*) filter (where status = 'REALIZADA'),
                       count(*) filter (where status = 'AGENDADA'),
                       count(*) filter (where status = 'REMARCADA') from passadas
                """, Map.of("aluno", aluno, "dia", agora.toLocalDate(), "hora", agora.toLocalTime()),
                (rs, i) -> new Contadores(rs.getLong(1), rs.getLong(2), rs.getLong(3)));
    }

    // A primeira chave é o id da origem imediata, inclusive para destinos ainda sem flush.
    public Map<UUID, List<Origem>> origens(Collection<Sessao> aulas) {
        var ids = aulas.stream().map(Sessao::getRemarcadaDeId).filter(Objects::nonNull).distinct().toList();
        var mapa = new HashMap<UUID, List<Origem>>();
        if (ids.isEmpty()) return mapa;
        jdbc.query("""
                with recursive caminho(chave, anterior, data, inicio, fim, nivel) as (
                    select id, remarcada_de_id, data, inicio, fim, 1 from sessao where id in (:ids)
                    union all
                    select c.chave, s.remarcada_de_id, s.data, s.inicio, s.fim, c.nivel + 1
                    from caminho c join sessao s on s.id = c.anterior
                )
                select chave, data, inicio, fim from caminho order by nivel
                """, Map.of("ids", ids), rs -> {
            mapa.computeIfAbsent(rs.getObject("chave", UUID.class), k -> new ArrayList<>())
                    .add(new Origem(rs.getObject("data", LocalDate.class), rs.getObject("inicio", LocalTime.class),
                            rs.getObject("fim", LocalTime.class)));
        });
        return mapa;
    }
}
