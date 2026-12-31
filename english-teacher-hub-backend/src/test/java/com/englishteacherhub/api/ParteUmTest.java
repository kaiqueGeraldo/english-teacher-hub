package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.professor.*;
import com.englishteacherhub.api.domain.aluno.*;
import jakarta.validation.Validation;
import java.time.*;
import java.util.*;
import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.service.agenda.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParteUmTest {
    private DadosAluno dados(boolean menor, String nome, String telefone, String email) {
        return new DadosAluno("Teste", null, menor ? null : "teste@example.test", Nivel.A1, "Teste", "#abcdef",
                StatusAluno.ATIVO, null, null, null, null, null, null, null, menor, nome, null, telefone, email);
    }

    @Test void encerramentoAbertoValidaAntesDeCancelar() {
        var banco = mock(AgendaRepository.class);
        var servico = new RecorrenciaService(banco, new ControleAgenda(banco), mock(GradeService.class));
        var id = UUID.randomUUID();
        var aluno = UUID.randomUUID();
        var data = LocalDate.now().plusWeeks(2);
        var regra = new Recorrencia(id, aluno, data.getDayOfWeek().getValue(), LocalTime.NOON,
                LocalTime.of(13, 0), data.minusWeeks(3), null, null);
        var aula = new Sessao(UUID.randomUUID(), aluno, data, regra.getInicio(), regra.getFim(),
                Estado.AGENDADA, id, null, null);
        when(banco.travar()).thenAnswer(i -> new Agenda(UUID.randomUUID(), 1));
        when(banco.obter(Recorrencia.class, id)).thenReturn(regra);
        when(banco.ocupantesDaRegra(id, data, null)).thenReturn(List.of(aula));
        when(banco.planejadas(List.of(aula))).thenReturn(Set.of(aula.getId())).thenReturn(Set.of());
        var corte = new DadosAgenda.Corte(1L, data);
        var erro = assertThrows(ErroApi.class, () -> servico.encerrar(id, corte));
        assertEquals("PLANO_PENDENTE", erro.getCodigo());
        assertNull(regra.getAteExclusivo());
        assertEquals(Estado.AGENDADA, aula.getStatus());
        assertEquals(2, servico.encerrar(id, corte).revisao());
        assertEquals(data, regra.getAteExclusivo());
        assertEquals(Estado.CANCELADA, aula.getStatus());
    }

    @Test void contatoDoResponsavel() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var v = factory.getValidator();
            var valido = dados(true, "Teste", null, "teste@example.test");
            assertTrue(v.validate(valido).isEmpty());
            assertTrue(v.validate(dados(true, "Teste", "+12025550123", null)).isEmpty());
            assertFalse(v.validate(dados(true, " ", "+12025550123", null)).isEmpty());
            assertFalse(v.validate(dados(true, "Teste", null, null)).isEmpty());
            assertFalse(v.validate(dados(true, "Teste", "123", "x")).isEmpty());
            var aluno = new Aluno(valido);
            aluno.atualizar(dados(false, "Teste", "123", "x"));
            assertNull(aluno.getResponsavelEmail());
            assertNull(aluno.getResponsavelNome());
        }
    }

    @Test void pagamentoCivilNaoAlteraAcesso() {
        var conta = new Professor("Teste", "teste@example.test", "hash", Papel.PROFESSOR);
        var agora = Instant.parse("2028-02-01T01:00:00Z");
        var hoje = LocalDate.of(2028, 1, 31);
        assertEquals("39.90", conta.getValorMensal().toString());
        conta.assinar(Plano.FUNDADOR, null, hoje.minusDays(1), "obs");
        assertEquals("29.90", conta.getValorMensal().toString());
        assertEquals(Plano.Situacao.EM_ATRASO, conta.getPlano().situacao(conta.getProximoVencimento(), hoje));
        assertEquals(Plano.Situacao.VENCE_EM_BREVE, Plano.PADRAO.situacao(hoje.plusDays(5), hoje));
        assertEquals(Plano.Situacao.EM_DIA, Plano.PADRAO.situacao(hoje.plusDays(6), hoje));
        assertEquals(Plano.Situacao.SEM_VENCIMENTO, Plano.PADRAO.situacao(null, hoje));
        assertEquals(Plano.Situacao.ISENTO, Plano.ISENTO.situacao(null, hoje));
        conta.registrarPagamento(null, agora);
        assertEquals(LocalDate.of(2028, 2, 29), conta.getProximoVencimento());
        assertEquals(agora, conta.getUltimoPagamentoEm());
        conta.registrarPagamento(null, agora);
        assertEquals(LocalDate.of(2028, 3, 29), conta.getProximoVencimento());
        conta.registrarPagamento(hoje.plusDays(7), agora);
        assertEquals(hoje.plusDays(7), conta.getProximoVencimento());
        assertTrue(conta.isAtivo());
    }
}
