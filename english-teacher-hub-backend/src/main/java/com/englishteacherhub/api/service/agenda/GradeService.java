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
        var trechos = banco.faixas(grade.getId()).stream()
                .map(f -> new Trecho(f.getDiaSemana(), f.getTipo(), f.getInicio(), f.getFim())).toList();
        return new GradeSemanal(grade.getId(), grade.getVigenteDesde(), grade.getInicio(), grade.getFim(), trechos);
    }

    public Lista<GradeSemanal> listar() {
        return new Lista<>(banco.revisao(), banco.grades().stream().map(this::montar).toList());
    }

    GradeSemanal vigente(LocalDate data) {
        return banco.grades().reversed().stream().filter(g -> !g.getVigenteDesde().isAfter(data))
                .findFirst().map(this::montar).orElse(null);
    }

    void validarRegra(Recorrencia regra) {
        var grades = banco.grades();
        var primeiraData = primeira(regra, regra.getDesde(), null);
        exigir(primeiraData != null, "A vigência deve incluir pelo menos uma aula.");
        exigir(!grades.isEmpty() && !primeiraData.isBefore(grades.getFirst().getVigenteDesde()),
                "Configure a grade antes de criar horários fixos.");
        LocalDate ate = null;
        for (var grade : grades.reversed()) {
            var data = primeira(regra, grade.getVigenteDesde(), ate);
            if (data != null) disponibilidade(montar(grade), data, regra.getInicio(), regra.getFim(), false);
            ate = grade.getVigenteDesde();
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
