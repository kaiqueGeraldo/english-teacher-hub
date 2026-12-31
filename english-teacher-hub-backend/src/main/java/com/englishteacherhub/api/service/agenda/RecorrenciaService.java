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

    public Lista<Recorrencia> futuras(UUID alunoId) {
        if (alunoId != null) controle.buscar(Aluno.class, alunoId);
        return new Lista<>(banco.revisao(), controle.regrasFuturas(alunoId, agora()));
    }

    public Lista<Recorrencia> listar(UUID alunoId) {
        if (alunoId != null) controle.buscar(Aluno.class, alunoId);
        return new Lista<>(banco.revisao(), banco.regras(alunoId));
    }

    @Transactional
    public RegraSalva criar(Fixo dados) {
        var agenda = controle.travar();
        controle.ativo(dados.alunoId());
        long revisao = controle.avancar(agenda, dados.revisao());
        var regra = new Recorrencia(null, dados.alunoId(), dados.diaSemana(), dados.inicio(), dados.fim(),
                dados.desde(), dados.ateExclusivo(), null);
        reservar(List.of(regra), false);
        return new RegraSalva(revisao, regra);
    }

    @Transactional
    public Lista<Recorrencia> lote(Lote dados) {
        var agenda = controle.travar();
        controle.ativo(dados.alunoId());
        long revisao = controle.avancar(agenda, dados.revisao());
        var novas = dados.itens().stream().map(i -> new Recorrencia(null, dados.alunoId(),
                i.diaSemana(), i.inicio(), i.fim(), dados.desde(), dados.ateExclusivo(), null)).toList();
        reservar(novas, true);
        return new Lista<>(revisao, novas);
    }

    // O lote compartilha aluno e vigência. Valida inclusive as linhas anteriores antes de inserir.
    private void reservar(List<Recorrencia> novas, boolean lote) {
        var base = novas.getFirst();
        var versoes = grades.versoes(base.getDesde(), base.getAteExclusivo());
        var existentes = new ArrayList<>(banco.regras(null));
        var sessoes = banco.sessoes(base.getDesde(), base.getAteExclusivo());
        var suprimidas = suprimidas(sessoes);
        var falhas = new ArrayList<ErroApi>();
        var mensagens = new ArrayList<String>();
        for (int i = 0; i < novas.size(); i++) {
            var regra = novas.get(i);
            try {
                horario(regra.getInicio(), regra.getFim());
                grades.validarRegra(regra, versoes);
                validarConflitos(regra, existentes, sessoes, suprimidas);
                existentes.add(regra);
            } catch (ErroApi erro) {
                if (!lote) throw erro;
                var dia = DayOfWeek.of(regra.getDiaSemana()).getDisplayName(
                        java.time.format.TextStyle.FULL, Locale.forLanguageTag("pt-BR"));
                falhas.add(erro);
                mensagens.add("Item %d · %s %s–%s. %s".formatted(i + 1, dia, regra.getInicio(), regra.getFim(), erro.getMessage()));
            }
        }
        if (!falhas.isEmpty()) throw ErroApi.lote(mensagens, falhas);
        novas.forEach(banco::inserir);
    }

    private void validarConflitos(Recorrencia regra, List<Recorrencia> existentes, List<Sessao> sessoes,
                                   Set<AgendaRepository.Raiz> suprimidas) {
        for (var outra : existentes) {
            if (regra.getDiaSemana() != outra.getDiaSemana()
                    || !cruza(regra.getInicio(), regra.getFim(), outra.getInicio(), outra.getFim())) continue;
            var data = primeiraAtiva(outra, regra.getDesde(), regra.getAteExclusivo(), suprimidas);
            if (data != null) throw colisao(data, outra.getInicio(), outra.getFim());
        }

        var linhagem = new HashSet<UUID>();
        var anterior = regra.getAnteriorId();
        var porId = new HashMap<UUID, Recorrencia>();
        if (anterior != null) existentes.forEach(r -> porId.put(r.getId(), r));
        while (anterior != null && linhagem.add(anterior))
            anterior = porId.get(anterior).getAnteriorId();
        var excecoes = new ErroApi(CONFLICT, "EXCECAO_EXISTENTE",
                "O novo horário recriaria uma aula cancelada ou remarcada. Escolha outra vigência.");
        for (var aula : sessoes) {
            if (!regra.ocorre(aula.getData())) continue;
            if (aula.ocupa() && cruza(regra.getInicio(), regra.getFim(), aula.getInicio(), aula.getFim()))
                throw colisao(aula.getData(), aula.getInicio(), aula.getFim());
            if (!aula.ocupa() && linhagem.contains(aula.getRecorrenciaId()))
                excecoes.comConflito(aula.getData(), aula.getInicio(), aula.getFim());
        }
        if (excecoes.getConflitos() != null) throw excecoes;
    }

    @Transactional
    public Mudanca alterar(UUID id, Alteracao dados) {
        var agenda = controle.travar();
        var anterior = controle.buscar(Recorrencia.class, id);
        long revisao = controle.avancar(agenda, dados.revisao());
        var nova = new Recorrencia(null, anterior.getAlunoId(), dados.diaSemana(), dados.inicio(), dados.fim(),
                dados.efetivaEm(), anterior.getAteExclusivo(), id);
        controle.ativo(anterior.getAlunoId());
        cortar(anterior, dados.efetivaEm(), false);
        reservar(List.of(nova), false);
        return new Mudanca(revisao, anterior, nova);
    }

    @Transactional
    public RegraSalva encerrar(UUID id, Corte dados) {
        var agenda = controle.travar();
        var regra = controle.buscar(Recorrencia.class, id);
        long revisao = controle.avancar(agenda, dados.revisao());
        cortar(regra, dados.efetivaEm(), true);
        return new RegraSalva(revisao, regra);
    }

    private void cortar(Recorrencia regra, LocalDate data, boolean encerramento) {
        var instante = agora();
        boolean inicioValido = encerramento
                ? !data.isBefore(ControleAgenda.corte(regra, instante))
                : data.isAfter(instante.toLocalDate()) && data.isAfter(regra.getDesde());
        exigir(inicioValido && (regra.getAteExclusivo() == null || data.isBefore(regra.getAteExclusivo())),
                encerramento ? "Escolha uma data dentro da vigência que preserve as aulas já iniciadas."
                        : "Escolha uma data futura dentro da vigência e posterior ao início.");
        if (banco.regras(regra.getAlunoId()).stream().anyMatch(r -> regra.getId().equals(r.getAnteriorId())))
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Esta regra já possui uma sucessora.");
        var afetadas = banco.ocupantesDaRegra(regra.getId(), data, regra.getAteExclusivo());
        var planejadas = banco.planejadas(afetadas);
        for (var aula : afetadas) {
            if (aula.getStatus() == Estado.AGENDADA && planejadas.contains(aula.getId()))
                throw conflito("PLANO_PENDENTE", "Remarque ou cancele a aula planejada antes de alterar o fixo.",
                        aula.getData(), aula.getInicio(), aula.getFim());
            if (!encerramento || aula.getStatus() != Estado.AGENDADA)
                throw conflito("ESTADO_INVALIDO", "Resolva a aula antes de alterar o fixo.",
                        aula.getData(), aula.getInicio(), aula.getFim());
        }
        afetadas.forEach(aula -> aula.cancelar("Encerramento do horário fixo"));
        regra.encerrar(data);
    }
}
