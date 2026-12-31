package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperacionalTest {
    private final AgendaRepository banco = mock(AgendaRepository.class);
    private final UUID id = UUID.randomUUID();
    private final LocalDate dia = LocalDate.of(2026, 12, 30);
    private final Aluno aluno = mock(Aluno.class);

    private Recorrencia regra(LocalDate desde, int hora) {
        return new Recorrencia(UUID.randomUUID(), id, 3, LocalTime.of(hora, 0), LocalTime.of(hora + 1, 0),
                desde, null, null);
    }

    @Test void ignoraSomenteExcecoesDaRegraDentroDaIntersecao() {
        var fixa = regra(dia, 9);
        var cancelada = new Sessao(UUID.randomUUID(), id, dia, fixa.getInicio(), fixa.getFim(),
                Estado.CANCELADA, fixa.getId(), null, null);
        var remarcada = new Sessao(UUID.randomUUID(), id, dia.plusWeeks(1), fixa.getInicio(), fixa.getFim(),
                Estado.REMARCADA, fixa.getId(), null, null);
        var excecoes = Calendario.suprimidas(List.of(cancelada, remarcada));
        assertNull(Calendario.primeiraAtiva(fixa, dia, dia.plusWeeks(2), excecoes));
        assertEquals(dia.plusWeeks(2), Calendario.primeiraAtiva(fixa, dia, null, excecoes));
        assertEquals(dia, Calendario.primeiraAtiva(regra(dia, 9), dia, null, excecoes));
        when(banco.vigentes(id, dia, null)).thenReturn(List.of(fixa));
        when(banco.suprimidas(id, dia)).thenReturn(excecoes);
        var controle = new ControleAgenda(banco);
        assertEquals(List.of(fixa), controle.regrasFuturas(id, dia.atStartOfDay()));
        fixa.encerrar(dia.plusDays(1));
        assertTrue(controle.regrasFuturas(id, dia.atStartOfDay()).isEmpty());
    }

    @Test void reutilizaDiaQuatroSemPerderConflitoDoDiaOnze() {
        var segunda = LocalDate.of(2027, 1, 4);
        var inicio = LocalTime.of(7, 30);
        var fim = LocalTime.of(8, 30);
        var antiga = new Recorrencia(UUID.randomUUID(), id, 1, inicio, fim, segunda, null, null);
        var cancelada = new Sessao(UUID.randomUUID(), id, segunda, inicio, fim, Estado.CANCELADA, antiga.getId(), null, null);
        when(banco.travar()).thenAnswer(i -> new Agenda(UUID.randomUUID(), 1));
        when(banco.obter(Aluno.class, id)).thenReturn(aluno);
        when(aluno.getStatus()).thenReturn(StatusAluno.ATIVO);
        when(banco.regras(null)).thenReturn(List.of(antiga));
        when(banco.sessoes(segunda, null)).thenReturn(List.of(cancelada));
        var servico = new RecorrenciaService(banco, new ControleAgenda(banco), mock(GradeService.class));
        var lote = new DadosAgenda.Lote(1L, id, segunda, null, List.of(new DadosAgenda.HorarioFixo(1, inicio, fim)));
        var erro = assertThrows(ErroApi.class, () -> servico.lote(lote));
        assertEquals(segunda.plusWeeks(1).toString(), erro.getConflitos().getFirst().data());
        antiga.encerrar(segunda.plusDays(1));
        assertEquals(1, servico.lote(lote).itens().size());
        verify(banco).inserir(any(Recorrencia.class));
    }

    @Test void encerraNaPrimeiraOcorrencia() {
        var inicio = Calendario.hoje().plusWeeks(1);
        var fixa = regra(inicio, 9);
        when(banco.travar()).thenReturn(new Agenda(UUID.randomUUID(), 4));
        when(banco.obter(Recorrencia.class, fixa.getId())).thenReturn(fixa);
        var servico = new RecorrenciaService(banco, new ControleAgenda(banco), mock(GradeService.class));
        servico.encerrar(fixa.getId(), new DadosAgenda.Corte(4L, inicio));
        assertEquals(inicio, fixa.getAteExclusivo());
        assertNull(Calendario.primeira(fixa, inicio, null));
    }

    @Test void preservaInicioExatoECortaFuturoSemGerarOcorrencia() {
        var instante = dia.atTime(10, 0);
        assertEquals(dia.plusDays(1), ControleAgenda.corte(regra(dia, 10), instante));
        assertEquals(dia, ControleAgenda.corte(regra(dia, 11), instante));
        assertEquals(dia.plusWeeks(1), ControleAgenda.corte(regra(dia.plusWeeks(1), 9), instante));
    }

    @Test void dashboardMudaSemanaNaMeiaNoitePaulista() {
        var historico = mock(HistoricoRepository.class);
        var domingo = LocalDate.of(2027, 1, 3);
        var aula = new Sessao(UUID.randomUUID(), id, domingo, LocalTime.MIDNIGHT, LocalTime.of(1, 0),
                Estado.AGENDADA, null, null, null);
        when(banco.sessoes(any(), any())).thenReturn(List.of(aula));
        when(banco.alunos(Set.of(id))).thenReturn(Map.of(id, aluno));
        when(historico.pendencias(any())).thenReturn(new HistoricoRepository.Pendencias(List.of(), 0),
                new HistoricoRepository.Pendencias(List.of(aula), 1));
        var servico = new DashboardService(banco, historico, mock(AlunoRepository.class));
        var virada = Instant.parse("2027-01-03T03:00:00Z");
        var antes = servico.consultar(Calendario.emSaoPaulo(virada.minusSeconds(1)));
        var depois = servico.consultar(Calendario.emSaoPaulo(virada));
        assertEquals(domingo.minusDays(1), antes.hoje());
        assertEquals(0, antes.resumoSemana().totalAulas());
        assertEquals(aula.getId(), antes.proximasAulas().getFirst().id());
        assertEquals(domingo, depois.hoje());
        assertEquals(new DashboardService.Dia(domingo, 1, 0, 1), depois.distribuicaoSemana().getFirst());
        assertTrue(depois.aulasHoje().getFirst().pendente());
        assertEquals(0, depois.resumoSemana().restantes());
        assertTrue(depois.proximasAulas().isEmpty());
        verify(banco).sessoes(domingo.minusWeeks(1), domingo.plusDays(7));
        verify(banco).sessoes(domingo, domingo.plusDays(8));
    }

    @Test void dashboardCombinaRaizesEProjecoesSemDuplicar() {
        var historico = mock(HistoricoRepository.class);
        var alunos = mock(AlunoRepository.class);
        var instante = dia.atTime(10, 0);
        var fixa = regra(dia, 9);
        var realizada = new Sessao(UUID.randomUUID(), id, dia, fixa.getInicio(), fixa.getFim(),
                Estado.REALIZADA, fixa.getId(), null, null);
        var planejada = new Sessao(UUID.randomUUID(), id, dia, LocalTime.NOON, LocalTime.of(13, 0),
                Estado.AGENDADA, null, null, null);
        var pendente = SessaoService.projetar(regra(dia, 10), dia);
        when(banco.vigentes(isNull(), any(), isNull())).thenReturn(List.of(fixa, regra(dia, 14), regra(dia, 10)));
        when(banco.sessoes(any(), any())).thenReturn(List.of(planejada, realizada));
        when(banco.alunos(Set.of(id))).thenReturn(Map.of(id, aluno));
        when(banco.planejadas(anyList())).thenReturn(Set.of(planejada.getId()));
        when(historico.pendencias(instante)).thenReturn(new HistoricoRepository.Pendencias(List.of(pendente), 15));
        when(alunos.contar(StatusAluno.ATIVO)).thenReturn(2L);
        var painel = new DashboardService(banco, historico, alunos).consultar(instante);
        assertEquals(new DashboardService.Resumo(4, 1, 2, 4, 15, 2, 240, 3), painel.resumoSemana());
        assertEquals(7, painel.distribuicaoSemana().size());
        assertEquals(new DashboardService.Dia(dia, 4, 1, 3), painel.distribuicaoSemana().get(3));
        assertEquals(5, painel.proximasAulas().size());
        assertEquals(12, painel.proximasAulas().getFirst().inicio().getHour());
        assertEquals(List.of(9, 10, 12, 14), painel.aulasHoje().stream().map(a -> a.inicio().getHour()).toList());
        assertTrue(painel.aulasHoje().get(2).temPlanejamento());
        assertEquals(3, painel.proximasSemPlanejamento().size());
        assertEquals(14, painel.proximasSemPlanejamento().getFirst().inicio().getHour());
        verify(banco).alunos(anySet());
        verify(banco).planejadas(anyList());
    }

    @Test void buscaAlemDeSeteDiasESuprimeRaizCancelada() {
        var historico = mock(HistoricoRepository.class);
        var desde = dia.plusWeeks(10);
        var fixa = regra(desde, 9);
        when(banco.vigentes(isNull(), any(), isNull())).thenReturn(List.of(fixa));
        when(banco.raizes(null, dia.plusDays(8), null)).thenReturn(Set.of(new AgendaRepository.Raiz(fixa.getId(), desde)));
        when(banco.alunos(Set.of(id))).thenReturn(Map.of(id, aluno));
        when(historico.pendencias(any())).thenReturn(new HistoricoRepository.Pendencias(List.of(), 0));
        var painel = new DashboardService(banco, historico, mock(AlunoRepository.class)).consultar(dia.atTime(12, 0));
        assertTrue(painel.proximasSemPlanejamento().isEmpty());
        assertEquals(5, painel.proximasAulas().size());
        assertEquals(desde.plusWeeks(1), painel.proximasAulas().getFirst().data());
        assertEquals(desde.plusWeeks(5), painel.proximasAulas().getLast().data());
    }

    @Test void inativacaoExigeRevisaoECancelaSomenteAgendadas() {
        var controle = new ControleAgenda(banco);
        var agenda = new Agenda(java.util.UUID.randomUUID(), 5);
        var data = Calendario.hoje().plusWeeks(2);
        var fixa = regra(data, 9);
        var agendada = new Sessao(UUID.randomUUID(), id, data, fixa.getInicio(), fixa.getFim(), Estado.AGENDADA, null, null, null);
        var realizada = new Sessao(UUID.randomUUID(), id, data, fixa.getInicio(), fixa.getFim(), Estado.REALIZADA, null, null, null);
        when(aluno.getId()).thenReturn(id);
        when(aluno.getStatus()).thenReturn(StatusAluno.ATIVO);
        when(banco.vigentes(eq(id), any(), isNull())).thenReturn(List.of(fixa));
        when(banco.futuras(eq(id), any())).thenReturn(List.of(agendada, realizada));
        when(banco.planejadas(List.of(agendada))).thenReturn(Set.of(agendada.getId()));
        when(banco.revisao()).thenReturn(5L);
        assertEquals(new ControleAgenda.Impacto(5, 1, 1, 1), controle.impacto(id));
        assertThrows(ErroApi.class, () -> controle.validarAluno(agenda, aluno, inativar(false, 5L)));
        assertThrows(ErroApi.class, () -> controle.validarAluno(agenda, aluno, inativar(true, null)));
        assertEquals(Estado.AGENDADA, agendada.getStatus());
        controle.validarAluno(agenda, aluno, inativar(true, 5L));
        assertEquals(6, agenda.getRevisao());
        assertEquals(data, fixa.getAteExclusivo());
        assertEquals(Estado.CANCELADA, agendada.getStatus());
        assertEquals(Estado.REALIZADA, realizada.getStatus());
    }

    private DadosAluno inativar(boolean confirmar, Long revisao) {
        return new DadosAluno("Teste", "+12025550123", null, Nivel.A1, "Prática", "#abcdef",
                StatusAluno.INATIVO, null, null, 0L, confirmar, revisao, null, null, false, null, null, null, null);
    }
}
