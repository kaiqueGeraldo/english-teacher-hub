package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.service.agenda.ControleAgenda;
import com.englishteacherhub.api.service.aluno.AlunoService;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EvolucaoNivelTest {
    private final UUID id = UUID.randomUUID();
    private final EvolucaoNivelRepository historico = mock(EvolucaoNivelRepository.class);

    private void editar(Nivel nivel, Boolean registrar) {
        var alunos = mock(AlunoRepository.class);
        var aluno = mock(Aluno.class);
        when(alunos.consultar(id)).thenReturn(Optional.of(aluno));
        when(aluno.getNivel()).thenReturn(Nivel.A1);
        when(aluno.getVersao()).thenReturn(0L);
        var dados = new DadosAluno("Teste", null, "a@example.test", nivel, "Teste", "#abcdef",
                StatusAluno.ATIVO, null, null, 0L, null, null, registrar, " Marco ", false, null, null, null, null);
        new AlunoService(alunos, mock(ControleAgenda.class), historico).atualizar(id, dados);
        verify(aluno).atualizar(dados);
    }

    @Test void registraPorPadrao() {
        editar(Nivel.A2, null);
        verify(historico).save(argThat(e -> id.equals(e.getAlunoId()) && e.getNivelAnterior() == Nivel.A1
                && e.getNivelNovo() == Nivel.A2 && "Marco".equals(e.getObservacao())));
    }

    @Test void ignoraCorrecaoENivelInalterado() {
        editar(Nivel.A2, false);
        editar(Nivel.A1, true);
        verifyNoInteractions(historico);
    }

    @Test void usaDataCivilERejeitaNiveisIguais() {
        var instante = Instant.parse("2026-12-28T01:30:00Z");
        var marco = new EvolucaoNivel(id, Nivel.A1, Nivel.A2, null, instante);
        assertEquals(LocalDate.of(2026, 12, 27), marco.getDataMudanca());
        assertThrows(IllegalArgumentException.class, () -> new EvolucaoNivel(id, Nivel.A1, Nivel.A1, null, instante));
    }
}
