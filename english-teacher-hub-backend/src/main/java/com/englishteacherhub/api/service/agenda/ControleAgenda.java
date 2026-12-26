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
    long iniciar(long revisao) {
        var agenda = banco.travar();
        if (agenda.getRevisao() != revisao)
            throw new ErroApi(CONFLICT, "VERSAO_DESATUALIZADA", "A agenda mudou. Atualize antes de confirmar.");
        return agenda.avancar();
    }

    public Agenda travar() { return banco.travar(); }

    public void validarAluno(Agenda agenda, Aluno aluno, DadosAluno dados) {
        if (dados.status() != StatusAluno.ATIVO && aluno.getStatus() != dados.status()) {
            var agora = agora();
            var hoje = agora.toLocalDate();
            if (banco.temSessoes(aluno.getId(), agora) || banco.regras(aluno.getId()).stream()
                    .anyMatch(r -> primeira(r, r.getInicio().isBefore(agora.toLocalTime())
                            ? hoje.plusDays(1) : hoje, null) != null))
                throw new ErroApi(CONFLICT, "ALUNO_VINCULADO", "Resolva as aulas e os horários fixos pendentes antes de mudar o status.");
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
