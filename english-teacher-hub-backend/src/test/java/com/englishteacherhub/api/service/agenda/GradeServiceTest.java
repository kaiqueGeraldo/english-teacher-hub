package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradeServiceTest {
    final AgendaRepository banco = mock(AgendaRepository.class);
    final GradeService service = new GradeService(banco, new ControleAgenda(banco));
    final LocalDate domingo = Calendario.hoje().with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
    final LocalDate desde = domingo.plusWeeks(1);
    final LocalTime oito = LocalTime.of(8, 0), nove = LocalTime.of(9, 0);
    final Grade base = new Grade(UUID.randomUUID(), domingo, oito, nove);
    final Grade futura = new Grade(UUID.randomUUID(), desde, oito, nove);
    final UUID id = futura.getId();

    @BeforeEach void preparar() {
        when(banco.travar()).thenReturn(new Agenda(java.util.UUID.randomUUID(), 3));
        when(banco.grades()).thenReturn(List.of(base, futura));
        when(banco.obter(Grade.class, id)).thenReturn(futura);
        when(banco.obter(Grade.class, base.getId())).thenReturn(base);
        when(banco.faixas(List.of(id, base.getId()))).thenReturn(List.of(
                new Faixa(null, id, 1, oito, nove, Tipo.LIVRE)));
    }

    @Test void primeiraGradeCobreSemanasAnteriores() {
        when(banco.grades()).thenReturn(List.of());
        var salva = service.salvar(null, new Disponibilidade(3L, null, oito, nove, List.of()));
        assertEquals(LocalDate.of(2019, 12, 29), salva.grade().vigenteDesde());
        verify(banco).sessoes(salva.grade().vigenteDesde(), null);
    }

    @Test void reaproveitaDomingoAtual() {
        var salva = service.salvar(null, new Disponibilidade(3L, null, oito, nove.plusHours(1), List.of()));
        assertEquals(base.getId(), salva.grade().id());
        assertEquals(4, salva.revisao());
        verify(banco).limparFaixas(base.getId());
        verify(banco, never()).inserir(any());
    }

    @Test void protegeBase() {
        assertEquals("ESTADO_INVALIDO", assertThrows(ErroApi.class, () -> service.excluir(base.getId(), 3)).getCodigo());
        verify(banco, never()).remover(any());
    }

    @Test void exigeRevisaoSobTrava() {
        assertEquals("VERSAO_DESATUALIZADA", assertThrows(ErroApi.class, () -> service.excluir(id, 2)).getCodigo());
        verify(banco).travar();
        verify(banco, never()).remover(any());
    }

    @Test void excluiSomenteAteProximaVersao() {
        var proxima = new Grade(UUID.randomUUID(), desde.plusWeeks(1), oito, nove);
        when(banco.grades()).thenReturn(List.of(base, futura, proxima));
        when(banco.regras(null)).thenReturn(List.of(new Recorrencia(UUID.randomUUID(), UUID.randomUUID(),
                1, oito, nove, proxima.getVigenteDesde(), null, null)));
        service.excluir(id, 3);
        verify(banco).sessoes(desde, proxima.getVigenteDesde());
        verify(banco).limparFaixas(id);
        verify(banco).remover(futura);
    }

    @Test void protegeFixoDistante() {
        when(banco.regras(null)).thenReturn(List.of(new Recorrencia(UUID.randomUUID(), UUID.randomUUID(),
                1, oito, nove, desde.plusYears(2), null, null)));
        verificarConflito();
    }

    @Test void protegeAvulsa() {
        when(banco.sessoes(desde, null)).thenReturn(List.of(new Sessao(UUID.randomUUID(), UUID.randomUUID(),
                desde.plusDays(1), oito, nove, Estado.AGENDADA, null, null, null)));
        verificarConflito();
    }

    private void verificarConflito() {
        var erro = assertThrows(ErroApi.class, () -> service.excluir(id, 3));
        assertEquals(409, erro.getStatus().value());
        assertEquals("INDISPONIVEL", erro.getCodigo());
        assertFalse(erro.getConflitos().isEmpty());
        verify(banco, never()).limparFaixas(any());
        verify(banco, never()).remover(any());
    }
}
