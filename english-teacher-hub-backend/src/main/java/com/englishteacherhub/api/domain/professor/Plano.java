package com.englishteacherhub.api.domain.professor;

import java.math.BigDecimal;
import java.time.*;

public enum Plano {
    FUNDADOR("29.90"), PADRAO("39.90"), ISENTO("0.00");

    private final BigDecimal sugestao;

    Plano(String valor) { sugestao = new BigDecimal(valor); }

    public BigDecimal valor(BigDecimal informado) {
        return this == ISENTO || informado == null ? sugestao : informado;
    }

    public enum Situacao { ISENTO, SEM_VENCIMENTO, EM_ATRASO, VENCE_EM_BREVE, EM_DIA }

    public Situacao situacao(LocalDate vencimento, LocalDate hoje) {
        if (this == ISENTO) return Situacao.ISENTO;
        if (vencimento == null) return Situacao.SEM_VENCIMENTO;
        if (vencimento.isBefore(hoje)) return Situacao.EM_ATRASO;
        return vencimento.isAfter(hoje.plusDays(5)) ? Situacao.EM_DIA : Situacao.VENCE_EM_BREVE;
    }

    static LocalDate hoje(Instant instante) {
        return instante.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
    }

    public static LocalDate avancar(LocalDate vencimento, LocalDate hoje) {
        return (vencimento == null || vencimento.isBefore(hoje) ? hoje : vencimento).plusMonths(1);
    }
}
