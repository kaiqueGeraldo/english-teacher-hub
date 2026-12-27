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

    private static final int LIMITE = 5;
    private static final Comparator<Sessao> ORDEM = Comparator.comparing(Sessao::getData).thenComparing(Sessao::getInicio);

    public record Dia(LocalDate data, long totalAulas, long realizadas, long agendadas) {}
    public record Resumo(long totalAulas, long realizadas, long restantes, int aulasHoje,
                         long pendenciasRegistro, long alunosAtivos, long minutosSemanais, int semPlanoProximos7Dias) {}
    public record Dashboard(LocalDate hoje, long revisao, boolean disponibilidadeConfigurada, Resumo resumoSemana, List<Aula> aulasHoje,
                            List<Aula> pendenciasRegistro, List<Aula> proximasSemPlanejamento,
                            List<Dia> distribuicaoSemana, List<Aula> proximasAulas) {}

    public Dashboard consultar() {
        return consultar(Calendario.agora());
    }

    Dashboard consultar(LocalDateTime agora) {
        var hoje = agora.toLocalDate();
        var domingo = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        var regras = banco.vigentes(null, domingo, null);
        var sessoes = banco.sessoes(domingo, hoje.plusDays(8));
        var pendentes = historico.pendencias(agora);
        var janela = domingo.datesUntil(hoje.plusDays(8))
                .flatMap(d -> ocupantes(d, regras, sessoes).stream())
                .sorted(ORDEM).toList();
        var proximas = new ArrayList<>(janela.stream().filter(s -> s.getStatus() == Estado.AGENDADA
                && s.getData().atTime(s.getInicio()).isAfter(agora)).limit(LIMITE).toList());
        if (proximas.size() < LIMITE)
            proximas.addAll(complementar(hoje.plusDays(8), regras, LIMITE - proximas.size()));
        var todas = Stream.of(janela, proximas, pendentes.itens()).flatMap(Collection::stream).distinct().toList();
        var nomes = banco.alunos(todas.stream().map(Sessao::getAlunoId).collect(Collectors.toSet()));
        var gravadas = todas.stream().filter(s -> s.getId() != null).toList();
        var planos = banco.planejadas(gravadas);
        var origens = historico.origensResumidas(gravadas);
        Function<Sessao, Aula> resumir = s -> montar(s, nomes.get(s.getAlunoId()), null, null, null,
                s.getId() != null && planos.contains(s.getId()), origens, agora);
        var aulas = janela.stream().map(resumir).toList();
        var dia = aulas.stream().filter(a -> a.data().equals(hoje)).toList();
        var semana = aulas.stream().filter(a -> a.data().isBefore(domingo.plusWeeks(1))).toList();
        var porData = semana.stream().collect(Collectors.groupingBy(Aula::data));
        var distribuicao = domingo.datesUntil(domingo.plusWeeks(1)).map(data -> {
            var itens = porData.getOrDefault(data, List.of());
            long realizadas = itens.stream().filter(a -> a.status() == Estado.REALIZADA).count();
            return new Dia(data, itens.size(), realizadas, itens.size() - realizadas);
        }).toList();
        var preparar = aulas.stream().filter(DashboardService::futura).filter(a -> !a.temPlanejamento()
                && !a.data().atTime(a.inicio()).isAfter(agora.plusWeeks(1))).toList();
        long minutos = semana.stream().mapToLong(a -> Duration.between(a.inicio(), a.fim()).toMinutes()).sum();
        var resumo = new Resumo(semana.size(), distribuicao.stream().mapToLong(Dia::realizadas).sum(),
                semana.stream().filter(DashboardService::futura).count(), dia.size(), pendentes.total(),
                alunos.contar(StatusAluno.ATIVO), minutos, preparar.size());
        return new Dashboard(hoje, banco.revisao(), banco.vigente(hoje) != null, resumo, dia,
                pendentes.itens().stream().map(resumir).toList(), preparar, distribuicao,
                proximas.stream().map(resumir).toList());
    }

    // O último candidato limita a busca. Raízes em qualquer estado suprimem a projeção.
    private List<Sessao> complementar(LocalDate desde, List<Recorrencia> regras, int limite) {
        var fila = new PriorityQueue<>(ORDEM.reversed());
        fila.addAll(banco.proximas(desde, limite));
        var ate = fila.size() == limite ? fila.element().getData() : null;
        var raizes = banco.raizes(null, desde, ate);
        for (var regra : regras) {
            var data = Calendario.primeira(regra, desde, null);
            while (data != null && regra.ocorre(data)) {
                var aula = projetar(regra, data);
                if (fila.size() == limite && ORDEM.compare(aula, fila.element()) >= 0) break;
                if (!raizes.contains(new AgendaRepository.Raiz(regra.getId(), data))) {
                    fila.add(aula);
                    if (fila.size() > limite) fila.remove();
                }
                data = data.plusWeeks(1);
            }
        }
        return fila.stream().sorted(ORDEM).toList();
    }

    private static boolean futura(Aula aula) {
        return aula.status() == Estado.AGENDADA && !aula.pendente();
    }
}
