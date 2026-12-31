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
public class GradeService {
    private static final LocalDate INICIO_BASE = LocalDate.of(2019, 12, 29);
    private final AgendaRepository banco;
    private final ControleAgenda controle;

    private GradeSemanal montar(Grade grade) {
        return montar(List.of(grade)).getFirst();
    }

    private List<GradeSemanal> montar(List<Grade> grades) {
        var trechos = new HashMap<UUID, List<Trecho>>();
        for (var faixa : banco.faixas(grades.stream().map(Grade::getId).toList())) {
            trechos.computeIfAbsent(faixa.getGradeId(), id -> new ArrayList<>())
                    .add(new Trecho(faixa.getDiaSemana(), faixa.getTipo(), faixa.getInicio(), faixa.getFim()));
        }
        return grades.stream().map(g -> new GradeSemanal(g.getId(), g.getVigenteDesde(), g.getInicio(),
                g.getFim(), trechos.getOrDefault(g.getId(), List.of()))).toList();
    }

    List<GradeSemanal> versoes(LocalDate desde, LocalDate ate) {
        var grades = banco.grades();
        int inicio = 0;
        while (inicio + 1 < grades.size() && !grades.get(inicio + 1).getVigenteDesde().isAfter(desde)) inicio++;
        return montar(grades.stream().skip(inicio).takeWhile(g -> ate == null || g.getVigenteDesde().isBefore(ate)).toList());
    }

    public Lista<GradeSemanal> listar() {
        return new Lista<>(banco.revisao(), montar(banco.grades()));
    }

    GradeSemanal vigente(LocalDate data) {
        var grade = banco.vigente(data);
        return grade == null ? null : montar(grade);
    }

    void validarRegra(Recorrencia regra, List<GradeSemanal> grades) {
        var primeiraData = primeira(regra, regra.getDesde(), null);
        exigir(primeiraData != null, "A vigência deve incluir pelo menos uma aula.");
        exigir(!grades.isEmpty() && !primeiraData.isBefore(grades.getFirst().vigenteDesde()),
                "Configure a grade antes de criar horários fixos.");
        LocalDate ate = null;
        for (var grade : grades.reversed()) {
            var data = primeira(regra, grade.vigenteDesde(), ate);
            if (data != null) disponibilidade(grade, data, regra.getInicio(), regra.getFim(), false);
            ate = grade.vigenteDesde();
        }
    }

    @Transactional
    public GradeSalva salvar(UUID id, Disponibilidade dados) {
        var agenda = controle.travar();
        var alvo = id == null ? null : controle.buscar(Grade.class, id);
        long revisao = controle.avancar(agenda, dados.revisao());
        validar(dados);
        var domingo = domingoAtual();
        var solicitado = Objects.requireNonNullElse(dados.vigenteDesde(), domingo);
        var grades = banco.grades();
        exigir(solicitado.equals(domingo) || (!grades.isEmpty() && solicitado.isAfter(domingo)),
                "Use o domingo atual na primeira grade e evite semanas passadas.");
        var desde = grades.isEmpty() ? INICIO_BASE : solicitado;
        var base = grades.reversed().stream().filter(g -> !g.getVigenteDesde().isAfter(desde))
                .findFirst().orElse(null);
        boolean substituir = base != null && base.getVigenteDesde().equals(desde);
        if (alvo != null) {
            exigir(desde.isAfter(domingo) && alvo.getVigenteDesde().equals(desde),
                    "Edite apenas versões futuras mantendo o domingo de início.");
        } else if (substituir && !desde.equals(domingo)) {
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Já existe uma grade nesse domingo.");
        }
        var proposta = new GradeSemanal(id, desde, dados.inicio(), dados.fim(), dados.faixas());
        validarImpacto(desde, proxima(grades, desde), base == null ? null : montar(base), proposta);
        var grade = substituir ? base : new Grade(null, desde, dados.inicio(), dados.fim());
        if (substituir) {
            banco.limparFaixas(grade.getId());
            grade.ajustar(dados.inicio(), dados.fim());
        } else banco.inserir(grade);
        for (var f : dados.faixas())
            banco.inserir(new Faixa(null, grade.getId(), f.diaSemana(), f.inicio(), f.fim(), f.tipo()));
        return new GradeSalva(revisao, montar(grade));
    }

    @Transactional
    public void excluir(UUID id, long revisao) {
        var agenda = controle.travar();
        var alvo = controle.buscar(Grade.class, id);
        controle.avancar(agenda, revisao);
        var desde = alvo.getVigenteDesde();
        var grades = banco.grades();
        var base = grades.reversed().stream().filter(g -> g.getVigenteDesde().isBefore(desde))
                .findFirst().orElse(null);
        if (desde.isBefore(domingoAtual()) || base == null)
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "A grade base e as semanas anteriores são protegidas.");
        var versoes = montar(List.of(alvo, base));
        validarImpacto(desde, proxima(grades, desde), versoes.getFirst(), versoes.getLast());
        banco.limparFaixas(id);
        banco.remover(alvo);
    }

    private static LocalDate domingoAtual() {
        return hoje().with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
    }

    private static LocalDate proxima(List<Grade> grades, LocalDate desde) {
        return grades.stream().map(Grade::getVigenteDesde).filter(d -> d.isAfter(desde)).findFirst().orElse(null);
    }

    private void validarImpacto(LocalDate desde, LocalDate ate, GradeSemanal anterior, GradeSemanal proposta) {
        var sessoes = banco.sessoes(desde, ate);
        var excecoes = suprimidas(sessoes);
        for (var regra : banco.regras(null)) {
            var data = primeiraAtiva(regra, desde, ate, excecoes);
            if (data != null) disponibilidade(proposta, data, regra.getInicio(), regra.getFim(), false);
        }
        for (var aula : sessoes) {
            if (!aula.ocupa()) continue;
            // Uma exceção já confirmada continua válida dentro dos limites diários.
            boolean excecao = anterior != null && !livre(anterior, aula.getData(), aula.getInicio(), aula.getFim());
            disponibilidade(proposta, aula.getData(), aula.getInicio(), aula.getFim(), excecao);
        }
    }
}
