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
public class SessaoService {
    private final AgendaRepository banco;
    private final ControleAgenda controle;
    private final GradeService grades;

    private static Sessao projetar(Recorrencia regra, LocalDate data) {
        return new Sessao(null, regra.getAlunoId(), data, regra.getInicio(), regra.getFim(),
                Estado.AGENDADA, regra.getId(), null);
    }

    static List<Sessao> ocupantes(LocalDate data, List<Recorrencia> regras, List<Sessao> sessoes) {
        var raizes = new HashSet<UUID>();
        var aulas = new ArrayList<Sessao>();
        for (var aula : sessoes) {
            if (!aula.getData().equals(data)) continue;
            raizes.add(aula.getRecorrenciaId());
            if (aula.ocupa()) aulas.add(aula);
        }
        for (var regra : regras)
            if (regra.ocorre(data) && !raizes.contains(regra.getId())) aulas.add(projetar(regra, data));
        return aulas;
    }

    public Semana semana(LocalDate inicio) {
        exigir(inicio.getDayOfWeek() == DayOfWeek.SUNDAY, "Selecione um domingo.");
        long revisao = banco.revisao();
        var grade = grades.vigente(inicio);
        var fim = inicio.plusWeeks(1);
        var regras = banco.regras(null);
        var sessoes = banco.sessoes(inicio, fim);
        var dias = new ArrayList<Dia>();
        for (var data = inicio; data.isBefore(fim); data = data.plusDays(1)) {
            var blocos = new ArrayList<Bloco>();
            dias.add(new Dia(data, blocos));
            if (grade == null) continue;
            var aulas = new HashMap<LocalTime, Sessao>();
            for (var aula : ocupantes(data, regras, sessoes)) aulas.put(aula.getInicio(), aula);
            for (var hora = grade.inicio(); hora.isBefore(grade.fim());) {
                var aula = aulas.get(hora);
                var limite = aula == null ? hora.plusMinutes(30) : aula.getFim();
                blocos.add(aula == null ? new Bloco(hora, limite, tipo(grade, data, hora).name(), null)
                        : new Bloco(hora, limite, "AULA", resumo(aula, null)));
                hora = limite;
            }
        }
        return new Semana(revisao, hoje(), inicio, fim, grade, dias);
    }

    private Aula resumo(Sessao aula, UUID destino) {
        var aluno = controle.buscar(Aluno.class, aula.getAlunoId());
        return new Aula(aula.ref(), aula.getId(), aluno.getId(), aluno.getNome(), aluno.getCor(),
                aula.getData(), aula.getInicio(), aula.getFim(), aula.getStatus(),
                aula.getRecorrenciaId(), aula.getRemarcadaDeId(), destino);
    }

    private Sessao resolver(String ref) {
        var partes = ref.split("_", -1);
        try {
            if (partes.length == 2 && partes[0].equals("s")) {
                var aula = controle.buscar(Sessao.class, UUID.fromString(partes[1]));
                if (aula.ref().equals(ref)) return aula;
            }
            if (partes.length == 3 && partes[0].equals("r")) {
                var id = UUID.fromString(partes[1]);
                var data = LocalDate.parse(partes[2]);
                if (!id.toString().equals(partes[1])) throw ControleAgenda.ausente();
                var raiz = banco.raiz(id, data);
                if (raiz != null) return raiz;
                var regra = controle.buscar(Recorrencia.class, id);
                if (regra.ocorre(data)) return projetar(regra, data);
            }
        } catch (IllegalArgumentException | DateTimeException e) {
            throw new ErroApi(BAD_REQUEST, "FORMATO_INVALIDO", "Referência inválida.");
        }
        throw ControleAgenda.ausente();
    }

    public Detalhe consultar(String ref) {
        long revisao = banco.revisao();
        var aula = resolver(ref);
        return new Detalhe(revisao, resumo(aula, aula.getStatus() == Estado.REMARCADA
                ? banco.destino(aula.getId()) : null));
    }

    private Sessao agendada(String ref) {
        var aula = resolver(ref);
        if (aula.getStatus() != Estado.AGENDADA)
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "A aula não está mais agendada.");
        return aula;
    }

    private void validarDestino(LocalDate data, LocalTime inicio, LocalTime fim, boolean permitir, Sessao origem) {
        horario(inicio, fim);
        if (origem != null) {
            exigir(!data.isBefore(hoje()), "Remarque para hoje ou depois.");
            exigir(!data.equals(origem.getData()) || !inicio.equals(origem.getInicio()) || !fim.equals(origem.getFim()),
                    "Escolha um destino diferente da origem.");
        }
        var aulas = ocupantes(data, banco.regras(null), banco.sessoes(data, data.plusDays(1)));
        for (var aula : aulas)
            if ((origem == null || !aula.ref().equals(origem.ref()))
                    && cruza(inicio, fim, aula.getInicio(), aula.getFim()))
                throw colisao(data, aula.getInicio(), aula.getFim());
        disponibilidade(grades.vigente(data), data, inicio, fim, permitir);
    }

    @Transactional
    public Detalhe criar(Avulsa dados) {
        long revisao = controle.iniciar(dados.revisao());
        controle.ativo(dados.alunoId());
        validarDestino(dados.data(), dados.inicio(), dados.fim(), dados.permitirForaDaGrade(), null);
        var aula = new Sessao(null, dados.alunoId(), dados.data(), dados.inicio(), dados.fim(),
                Estado.AGENDADA, null, null);
        banco.inserir(aula);
        return new Detalhe(revisao, resumo(aula, null));
    }

    @Transactional
    public Detalhe cancelar(String ref, Revisao dados) {
        long revisao = controle.iniciar(dados.revisao());
        var aula = agendada(ref);
        aula.cancelar();
        if (aula.getId() == null) banco.inserir(aula);
        return new Detalhe(revisao, resumo(aula, null));
    }

    @Transactional
    public Remarcacao remarcar(String ref, Destino dados) {
        long revisao = controle.iniciar(dados.revisao());
        var origem = agendada(ref);
        controle.ativo(origem.getAlunoId());
        validarDestino(dados.data(), dados.inicio(), dados.fim(), dados.permitirForaDaGrade(), origem);
        origem.remarcar();
        if (origem.getId() == null) banco.inserir(origem);
        // Libera o intervalo antes do INSERT, inclusive ao deslocar meia hora no mesmo dia.
        banco.sincronizar();
        var destino = new Sessao(null, origem.getAlunoId(), dados.data(), dados.inicio(), dados.fim(),
                Estado.AGENDADA, null, origem.getId());
        banco.inserir(destino);
        return new Remarcacao(revisao, resumo(origem, destino.getId()), resumo(destino, null));
    }
}
