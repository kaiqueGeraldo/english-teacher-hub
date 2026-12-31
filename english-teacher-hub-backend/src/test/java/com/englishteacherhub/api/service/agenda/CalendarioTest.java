package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.englishteacherhub.api.service.agenda.Calendario.*;

class CalendarioTest {
    final LocalDate domingo = LocalDate.of(2026, 12, 27);
    final LocalTime oito = LocalTime.of(8, 0), nove = oito.plusHours(1), dez = nove.plusHours(1);
    final Recorrencia regra = new Recorrencia(UUID.randomUUID(), UUID.randomUUID(), 5,
            oito, nove, domingo, null, null);

    @Test void cincoFaixasPorDiaIncluindoPausas() {
        var faixas = new ArrayList<Trecho>();
        for (int dia = 1; dia <= 2; dia++)
            for (int i = 0; i < 5; i++)
                faixas.add(new Trecho(dia, i % 2 == 0 ? Tipo.LIVRE : Tipo.INTERVALO,
                        oito.plusHours(i), nove.plusHours(i)));
        validar(new Disponibilidade(0L, domingo, oito, oito.plusHours(6), faixas));
        faixas.add(new Trecho(1, Tipo.BLOQUEADO, oito.plusHours(5), oito.plusHours(6)));
        assertThrows(ErroApi.class, () -> validar(new Disponibilidade(0L, domingo, oito, oito.plusHours(6), faixas)));
    }

    @Test void intervalosSemiabertos() {
        assertFalse(cruza(oito, nove, nove, dez));
        assertTrue(cruza(oito, nove, oito.plusMinutes(30), dez));
        assertTrue(cruza(oito, nove, oito, nove));
        assertThrows(ErroApi.class, () -> horario(oito.plusMinutes(15), nove));
        assertThrows(ErroApi.class, () -> horario(oito, oito));
        assertThrows(ErroApi.class, () -> horario(nove, oito));
        assertThrows(ErroApi.class, () -> horario(oito, nove.plusSeconds(1)));
    }

    @Test void viradaDeAnoELimiteExclusivo() {
        var sexta = LocalDate.of(2027, 1, 1);
        assertNull(primeira(regra, domingo, sexta));
        assertEquals(sexta, primeira(regra, domingo, sexta.plusDays(1)));
        assertEquals(sexta.plusWeeks(5000), primeira(regra, sexta.plusWeeks(5000), null));
    }

    @Test void lacunasPausasELimites() {
        var grade = new GradeSemanal(null, domingo, oito, dez, List.of(
                new Trecho(7, Tipo.LIVRE, oito, oito.plusMinutes(30)),
                new Trecho(7, Tipo.LIVRE, oito.plusMinutes(30), nove),
                new Trecho(7, Tipo.INTERVALO, nove, nove.plusMinutes(30))));
        assertTrue(livre(grade, domingo, oito, nove));
        assertFalse(livre(grade, domingo, oito, dez));
        assertEquals(Tipo.BLOQUEADO, tipo(grade, domingo, nove.plusMinutes(30)));
        disponibilidade(grade, domingo, nove, dez, true);
        assertThrows(ErroApi.class, () -> disponibilidade(grade, domingo, nove, dez, false));
        assertThrows(ErroApi.class, () -> disponibilidade(grade, domingo, oito, dez.plusHours(1), true));
    }

    @Test void raizTerminalSuprimeSomenteSuaData() {
        var sexta = domingo.plusDays(5);
        for (var estado : List.of(Estado.CANCELADA, Estado.REMARCADA)) {
            var raiz = new Sessao(UUID.randomUUID(), regra.getAlunoId(), sexta, oito, nove, estado, regra.getId(), null, null);
            assertTrue(SessaoService.ocupantes(sexta, List.of(regra), List.of(raiz)).isEmpty());
            assertEquals(1, SessaoService.ocupantes(sexta.plusWeeks(1), List.of(regra), List.of(raiz)).size());
        }
    }

    @Test void revisaoAntigaNaoAvanca() {
        var banco = org.mockito.Mockito.mock(AgendaRepository.class);
        var agenda = new Agenda(java.util.UUID.randomUUID(), 8);
        org.mockito.Mockito.when(banco.travar()).thenReturn(agenda);
        var controle = new ControleAgenda(banco);
        assertEquals(9, controle.avancar(controle.travar(), 8));
        assertEquals("VERSAO_DESATUALIZADA", assertThrows(ErroApi.class, () -> controle.avancar(controle.travar(), 8)).getCodigo());
        assertEquals(9, agenda.getRevisao());
    }
}
