package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.Aula;
import com.englishteacherhub.api.domain.aluno.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
import java.util.stream.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.englishteacherhub.api.service.agenda.SessaoService.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class DashboardService {
    private final AgendaRepository banco;
    private final HistoricoRepository historico;
    private final AlunoRepository alunos;

    public record Resumo(long totalAulas, long realizadas, long restantes, int aulasHoje,
                         long pendenciasRegistro, long alunosAtivos) {}
    public record Dashboard(LocalDate hoje, long revisao, Resumo resumoSemana, List<Aula> aulasHoje,
                            List<Aula> pendenciasRegistro, List<Aula> proximasSemPlanejamento) {}

    public Dashboard consultar() {
        return consultar(Calendario.agora());
    }

    Dashboard consultar(LocalDateTime agora) {
        var hoje = agora.toLocalDate();
        var domingo = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        var regras = banco.regras(null);
        var sessoes = banco.sessoes(domingo, hoje.plusDays(8));
        var pendentes = historico.pendencias(agora);
        var janela = domingo.datesUntil(hoje.plusDays(8))
                .flatMap(d -> ocupantes(d, regras, sessoes).stream())
                .sorted(Comparator.comparing(Sessao::getData).thenComparing(Sessao::getInicio)).toList();
        var todas = Stream.concat(janela.stream(), pendentes.itens().stream()).toList();
        var nomes = banco.alunos(todas.stream().map(Sessao::getAlunoId).collect(Collectors.toSet()));
        var gravadas = todas.stream().filter(s -> s.getId() != null).toList();
        var planos = banco.planejadas(gravadas);
        var origens = historico.origens(gravadas);
        Function<Sessao, Aula> resumir = s -> montar(s, nomes.get(s.getAlunoId()), null, null, null,
                s.getId() != null && planos.contains(s.getId()), origens, agora);
        var aulas = janela.stream().map(resumir).toList();
        var dia = aulas.stream().filter(a -> a.data().equals(hoje)).toList();
        var semana = aulas.stream().filter(a -> a.data().isBefore(domingo.plusWeeks(1))).toList();
        var resumo = new Resumo(semana.size(), semana.stream().filter(a -> a.status() == Estado.REALIZADA).count(),
                semana.stream().filter(DashboardService::futura).count(), dia.size(), pendentes.total(),
                alunos.countByStatus(StatusAluno.ATIVO));
        var preparar = aulas.stream().filter(DashboardService::futura).filter(a -> !a.temPlanejamento()
                && !a.data().atTime(a.inicio()).isAfter(agora.plusWeeks(1))).toList();
        return new Dashboard(hoje, banco.revisao(), resumo, dia,
                pendentes.itens().stream().map(resumir).toList(), preparar);
    }

    private static boolean futura(Aula aula) {
        return aula.status() == Estado.AGENDADA && !aula.pendente();
    }
}
