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
        return banco.grades().reversed().stream().filter(g -> !g.getVigenteDesde().isAfter(data))
                .findFirst().map(this::montar).orElse(null);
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
        long revisao = controle.iniciar(dados.revisao());
        validar(dados);
        var desde = dados.vigenteDesde();
        var grades = banco.grades();
        var hoje = hoje();
        exigir(grades.isEmpty() ? desde.equals(hoje.minusDays(hoje.getDayOfWeek().getValue() % 7))
                : desde.isAfter(hoje), "Use o domingo atual na primeira grade e domingos futuros nas próximas.");
        var anterior = vigente(desde);
        var ate = grades.stream().map(Grade::getVigenteDesde).filter(d -> d.isAfter(desde)).findFirst().orElse(null);
        var proposta = new GradeSemanal(id, desde, dados.inicio(), dados.fim(), dados.faixas());
        Grade grade;
        if (id == null) {
            if (anterior != null && anterior.vigenteDesde().equals(desde))
                throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Já existe uma grade nesse domingo.");
            grade = new Grade(null, desde, dados.inicio(), dados.fim());
        } else {
            grade = controle.buscar(Grade.class, id);
            exigir(grade.getVigenteDesde().equals(desde), "Mantenha o domingo de início da versão.");
        }

        for (var regra : banco.regras(null)) {
            var data = primeira(regra, desde, ate);
            if (data != null) disponibilidade(proposta, data, regra.getInicio(), regra.getFim(), false);
        }
        for (var aula : banco.sessoes(desde, ate)) {
            if (!aula.ocupa()) continue;
            // Uma exceção já confirmada continua válida dentro dos limites diários.
            boolean excecao = anterior != null && !livre(anterior, aula.getData(), aula.getInicio(), aula.getFim());
            disponibilidade(proposta, aula.getData(), aula.getInicio(), aula.getFim(), excecao);
        }
        if (id == null) banco.inserir(grade);
        else {
            banco.limparFaixas(id);
            grade.ajustar(dados.inicio(), dados.fim());
        }
        for (var f : dados.faixas())
            banco.inserir(new Faixa(null, grade.getId(), f.diaSemana(), f.inicio(), f.fim(), f.tipo()));
        return new GradeSalva(revisao, montar(grade));
    }
}
