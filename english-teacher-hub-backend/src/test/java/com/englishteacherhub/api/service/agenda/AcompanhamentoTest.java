package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AcompanhamentoTest {
    LocalDate data = LocalDate.of(2026, 12, 27);
    LocalTime hora = LocalTime.of(8, 0);

    @Test void excluiInicioExatoEUneSomenteContiguos() {
        var blocos = new ArrayList<Bloco>();
        for (int i = -1; i < 5; i++)
            blocos.add(new Bloco(hora.plusMinutes(i * 30), hora.plusMinutes((i + 1) * 30),
                    i == 3 ? "INTERVALO" : "LIVRE", null));
        var semana = new Semana(3, data, data, data.plusWeeks(1), null, List.of(new Dia(data, blocos)));
        var vagas = SessaoService.exportar(semana, data.atTime(hora));
        assertEquals(List.of(new Vaga(hora.plusMinutes(30), hora.plusMinutes(90)),
                new Vaga(hora.plusHours(2), hora.plusMinutes(150))), vagas.dias().getFirst().faixas());
        assertEquals("""
                Olá! Estes são meus horários livres de 27/12 a 02/01 (horário de Brasília).

                Domingo (27/12)
                • 08:30 às 09:30
                • 10:00 às 10:30

                Qual desses horários fica melhor para você?""", vagas.texto());
        assertTrue(SessaoService.exportar(semana, data.plusDays(1).atStartOfDay()).dias().isEmpty());
    }

    @Test void proximaPulaCanceladaERespeitaFimExclusivo() {
        var regra = new Recorrencia(UUID.randomUUID(), UUID.randomUUID(), 7, hora, hora.plusHours(1), data, null, null);
        var cancelada = new AgendaRepository.Raiz(regra.getId(), data.plusWeeks(1));
        var raizes = Set.of(cancelada);
        var gravada = SessaoService.projetar(regra, data.plusWeeks(3));
        assertSame(gravada, PerfilService.proxima(data.atTime(hora), List.of(regra), gravada,
                Set.of(cancelada, new AgendaRepository.Raiz(regra.getId(), data.plusWeeks(2)))));
        assertEquals(data.plusWeeks(2), PerfilService.proxima(data.atTime(hora),
                List.of(regra), null, raizes).getData());
        regra.encerrar(data.plusWeeks(2));
        assertNull(PerfilService.proxima(data.atTime(hora), List.of(regra), null, raizes));
    }
}
