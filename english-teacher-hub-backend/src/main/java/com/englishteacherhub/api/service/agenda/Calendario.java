package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

import java.time.temporal.TemporalAdjusters;

final class Calendario {
    private Calendario() {}

    static LocalDateTime agora() { return emSaoPaulo(Clock.systemUTC().instant()); }
    static LocalDateTime emSaoPaulo(Instant instante) {
        return LocalDateTime.ofInstant(instante, ZoneId.of("America/Sao_Paulo"));
    }
    static LocalDate hoje() { return agora().toLocalDate(); }

    static void exigir(boolean valido, String mensagem) {
        if (!valido) throw new ErroApi(UNPROCESSABLE_CONTENT, "DADOS_INVALIDOS", mensagem);
    }

    static void horario(LocalTime inicio, LocalTime fim) {
        exigir(inicio.isBefore(fim) && alinhado(inicio) && alinhado(fim),
                "Use horários crescentes no mesmo dia, em blocos de 30 minutos.");
    }

    private static boolean alinhado(LocalTime hora) {
        return hora.getMinute() % 30 == 0 && hora.getSecond() == 0 && hora.getNano() == 0;
    }

    static boolean cruza(LocalTime inicio, LocalTime fim, LocalTime outroInicio, LocalTime outroFim) {
        return inicio.isBefore(outroFim) && outroInicio.isBefore(fim);
    }

    static Set<AgendaRepository.Raiz> suprimidas(List<Sessao> sessoes) {
        var datas = new HashSet<AgendaRepository.Raiz>();
        for (var aula : sessoes)
            if (aula.getRecorrenciaId() != null && !aula.ocupa())
                datas.add(new AgendaRepository.Raiz(aula.getRecorrenciaId(), aula.getData()));
        return datas;
    }

    // Cada avanço consome uma exceção persistida, mesmo para uma série sem fim.
    static LocalDate primeiraAtiva(Recorrencia regra, LocalDate desde, LocalDate ate,
                                   Set<AgendaRepository.Raiz> suprimidas) {
        var data = primeira(regra, desde, ate);
        while (data != null && suprimidas.contains(new AgendaRepository.Raiz(regra.getId(), data)))
            data = primeira(regra, data.plusWeeks(1), ate);
        return data;
    }

    // Primeiro dia comum entre a regra e [desde, ate). Limite nulo significa vigência aberta.
    static LocalDate primeira(Recorrencia regra, LocalDate desde, LocalDate ate) {
        var inicio = desde.isAfter(regra.getDesde()) ? desde : regra.getDesde();
        var data = inicio.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(regra.getDiaSemana())));
        return (ate == null || data.isBefore(ate)) && regra.ocorre(data) ? data : null;
    }

    static void validar(Disponibilidade dados) {
        horario(dados.inicio(), dados.fim());
        exigir(dados.vigenteDesde() == null || dados.vigenteDesde().getDayOfWeek() == DayOfWeek.SUNDAY, "A grade deve começar no domingo.");
        var quantidades = new HashMap<Integer, Integer>();
        var limites = new HashMap<Integer, LocalTime>();
        for (var faixa : dados.faixas().stream().sorted(Comparator.comparing(Trecho::inicio)).toList()) {
            exigir(quantidades.merge(faixa.diaSemana(), 1, Integer::sum) <= 5,
                    "Use no máximo cinco faixas por dia, incluindo intervalos e bloqueios.");
            horario(faixa.inicio(), faixa.fim());
            exigir(!faixa.inicio().isBefore(dados.inicio()) && !faixa.fim().isAfter(dados.fim()),
                    "As faixas devem ficar dentro dos limites diários.");
            if (faixa.inicio().isBefore(limites.getOrDefault(faixa.diaSemana(), dados.inicio())))
                throw new ErroApi(CONFLICT, "SOBREPOSICAO", "Há faixas sobrepostas no mesmo dia.");
            limites.put(faixa.diaSemana(), faixa.fim());
        }
    }

    static Tipo tipo(GradeSemanal grade, LocalDate data, LocalTime hora) {
        return grade.faixas().stream().filter(f -> f.diaSemana() == data.getDayOfWeek().getValue()
                && !hora.isBefore(f.inicio()) && hora.isBefore(f.fim()))
                .map(Trecho::tipo).findFirst().orElse(Tipo.BLOQUEADO);
    }

    static boolean livre(GradeSemanal grade, LocalDate data, LocalTime inicio, LocalTime fim) {
        for (var hora = inicio; hora.isBefore(fim); hora = hora.plusMinutes(30))
            if (tipo(grade, data, hora) != Tipo.LIVRE) return false;
        return true;
    }

    static void disponibilidade(GradeSemanal grade, LocalDate data, LocalTime inicio, LocalTime fim, boolean permitir) {
        if (grade == null || inicio.isBefore(grade.inicio()) || fim.isAfter(grade.fim()))
            throw new ErroApi(CONFLICT, "INDISPONIVEL", "Horário fora dos limites diários da grade.")
                    .comConflito(data, inicio, fim, "FORA_DOS_LIMITES");
        if (!permitir && !livre(grade, data, inicio, fim))
            throw conflito("INDISPONIVEL", "O horário inclui intervalo ou bloqueio.", data, inicio, fim);
    }

    static ErroApi conflito(String codigo, String mensagem, LocalDate data, LocalTime inicio, LocalTime fim) {
        return new ErroApi(CONFLICT, codigo, mensagem).comConflito(data, inicio, fim);
    }

    static ErroApi colisao(LocalDate data, LocalTime inicio, LocalTime fim) {
        return conflito("SOBREPOSICAO", "Já existe uma aula nesse horário.", data, inicio, fim);
    }
}
