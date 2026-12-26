package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.englishteacherhub.api.service.agenda.Calendario.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RecorrenciaService {
    private final AgendaRepository banco;
    private final ControleAgenda controle;
    private final GradeService grades;

    public Lista<Recorrencia> listar(UUID alunoId) {
        return new Lista<>(banco.revisao(), banco.regras(alunoId));
    }

    @Transactional
    public RegraSalva criar(Fixo dados) {
        long revisao = controle.iniciar(dados.revisao());
        var regra = new Recorrencia(null, dados.alunoId(), dados.diaSemana(), dados.inicio(), dados.fim(),
                dados.desde(), dados.ateExclusivo(), null);
        reservar(regra);
        return new RegraSalva(revisao, regra);
    }

    private void reservar(Recorrencia regra) {
        controle.ativo(regra.getAlunoId());
        horario(regra.getInicio(), regra.getFim());
        grades.validarRegra(regra);
        for (var outra : banco.regras(null)) {
            if (regra.getDiaSemana() != outra.getDiaSemana()
                    || !cruza(regra.getInicio(), regra.getFim(), outra.getInicio(), outra.getFim())) continue;
            var data = primeira(regra, outra.getDesde(), outra.getAteExclusivo());
            if (data != null) throw colisao(data, outra.getInicio(), outra.getFim());
        }

        var linhagem = new HashSet<UUID>();
        var anterior = regra.getAnteriorId();
        while (anterior != null && linhagem.add(anterior))
            anterior = controle.buscar(Recorrencia.class, anterior).getAnteriorId();
        var excecoes = new ErroApi(CONFLICT, "EXCECAO_EXISTENTE",
                "O novo horário recriaria uma aula cancelada ou remarcada. Escolha outra vigência.");
        for (var aula : banco.sessoes(regra.getDesde(), regra.getAteExclusivo())) {
            if (!regra.ocorre(aula.getData())) continue;
            if (aula.ocupa() && cruza(regra.getInicio(), regra.getFim(), aula.getInicio(), aula.getFim()))
                throw colisao(aula.getData(), aula.getInicio(), aula.getFim());
            if (!aula.ocupa() && linhagem.contains(aula.getRecorrenciaId()))
                excecoes.comConflito(aula.getData(), aula.getInicio(), aula.getFim());
        }
        if (excecoes.getConflitos() != null) throw excecoes;
        banco.inserir(regra);
    }

    @Transactional
    public Mudanca alterar(UUID id, Alteracao dados) {
        long revisao = controle.iniciar(dados.revisao());
        var anterior = controle.buscar(Recorrencia.class, id);
        var nova = new Recorrencia(null, anterior.getAlunoId(), dados.diaSemana(), dados.inicio(), dados.fim(),
                dados.efetivaEm(), anterior.getAteExclusivo(), id);
        cortar(anterior, dados.efetivaEm());
        reservar(nova);
        return new Mudanca(revisao, anterior, nova);
    }

    @Transactional
    public RegraSalva encerrar(UUID id, Corte dados) {
        long revisao = controle.iniciar(dados.revisao());
        var regra = controle.buscar(Recorrencia.class, id);
        cortar(regra, dados.efetivaEm());
        return new RegraSalva(revisao, regra);
    }

    private void cortar(Recorrencia regra, LocalDate data) {
        exigir(data.isAfter(hoje()) && data.isAfter(regra.getDesde())
                && (regra.getAteExclusivo() == null || data.isBefore(regra.getAteExclusivo())),
                "Escolha uma data futura dentro da vigência e posterior ao início.");
        if (banco.regras(regra.getAlunoId()).stream().anyMatch(r -> regra.getId().equals(r.getAnteriorId())))
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Esta regra já possui uma sucessora.");
        for (var aula : banco.sessoes(data, regra.getAteExclusivo()))
            if (regra.getId().equals(aula.getRecorrenciaId()) && aula.ocupa()) {
                if (aula.getStatus() == Estado.AGENDADA && banco.obter(Planejamento.class, aula.getId()) != null)
                    throw conflito("PLANO_PENDENTE", "Remarque ou cancele a aula planejada antes de alterar o fixo.",
                            aula.getData(), aula.getInicio(), aula.getFim());
                throw conflito("ESTADO_INVALIDO", "Resolva a aula antes de alterar o fixo.",
                        aula.getData(), aula.getInicio(), aula.getFim());
            }
        regra.encerrar(data);
    }
}
