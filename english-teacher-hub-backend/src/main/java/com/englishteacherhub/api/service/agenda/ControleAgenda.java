package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import static com.englishteacherhub.api.service.agenda.Calendario.*;

@Component
@RequiredArgsConstructor
public class ControleAgenda {
    private final AgendaRepository banco;

    // A transação do chamador mantém a trava até o commit, inclusive durante o flush.
    long avancar(Agenda agenda, long revisao) {
        if (agenda.getRevisao() != revisao)
            throw new ErroApi(CONFLICT, "VERSAO_DESATUALIZADA", "A agenda mudou. Atualize antes de confirmar.");
        return agenda.avancar();
    }

    public Agenda travar() { return banco.travar(); }

    public record Impacto(long revisao, int recorrencias, int aulasFuturas, int comPlanejamento) {}

    private record Vinculos(List<Recorrencia> regras, List<Sessao> aulas) {
        boolean existem() { return !regras.isEmpty() || !aulas.isEmpty(); }
    }

    List<Recorrencia> regrasFuturas(UUID id, LocalDateTime instante) {
        var regras = banco.vigentes(id, instante.toLocalDate(), null);
        if (regras.isEmpty()) return regras;
        var excecoes = banco.suprimidas(id, instante.toLocalDate());
        return regras.stream().filter(r -> primeiraAtiva(r, corte(r, instante), null, excecoes) != null).toList();
    }

    private Vinculos vinculos(UUID id, LocalDateTime instante) {
        var regras = regrasFuturas(id, instante);
        var aulas = banco.futuras(id, instante).stream().filter(s -> s.getStatus() == Estado.AGENDADA).toList();
        return new Vinculos(regras, aulas);
    }

    static LocalDate corte(Recorrencia regra, LocalDateTime instante) {
        var hoje = instante.toLocalDate();
        if (regra.getDesde().isAfter(hoje)) return regra.getDesde();
        return regra.ocorre(hoje) && !regra.getInicio().isAfter(instante.toLocalTime()) ? hoje.plusDays(1) : hoje;
    }

    public Impacto impacto(UUID id) {
        var vinculos = vinculos(id, agora());
        return new Impacto(banco.revisao(), vinculos.regras().size(), vinculos.aulas().size(),
                banco.planejadas(vinculos.aulas()).size());
    }

    public void validarAluno(Agenda agenda, Aluno aluno, DadosAluno dados) {
        if (dados.status() != StatusAluno.ATIVO && aluno.getStatus() != dados.status()) {
            boolean confirmado = Boolean.TRUE.equals(dados.encerrarVinculosFuturos());
            if (confirmado && !Objects.equals(dados.revisao(), agenda.getRevisao()))
                throw ErroApi.versaoDesatualizada();
            var instante = agora();
            var vinculos = vinculos(aluno.getId(), instante);
            if (vinculos.existem() && !confirmado)
                throw new ErroApi(CONFLICT, "ALUNO_VINCULADO", "Confira os vínculos futuros antes de mudar o status.");
            vinculos.regras().forEach(r -> r.encerrar(corte(r, instante)));
            vinculos.aulas().forEach(aula -> aula.cancelar(null));
        }
        if (aluno.getStatus() != dados.status() || !aluno.getNome().equals(dados.nome())
                || !aluno.getCor().equals(dados.cor())) agenda.avancar();
    }

    public void validarExclusao(UUID id) {
        if (banco.temSessoes(id, null) || !banco.regras(id).isEmpty())
            throw new ErroApi(CONFLICT, "ALUNO_VINCULADO", "Há histórico na agenda. Inative o aluno para preservá-lo.");
    }

    <T> T buscar(Class<T> tipo, UUID id) {
        var valor = banco.obter(tipo, id);
        if (valor == null) throw ausente();
        return valor;
    }

    static ErroApi ausente() {
        return new ErroApi(NOT_FOUND, "NAO_ENCONTRADO", "Registro não encontrado.");
    }

    void ativo(UUID id) {
        if (buscar(Aluno.class, id).getStatus() != StatusAluno.ATIVO)
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Selecione um aluno ativo.");
    }
}
