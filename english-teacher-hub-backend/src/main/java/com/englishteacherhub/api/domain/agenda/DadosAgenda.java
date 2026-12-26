package com.englishteacherhub.api.domain.agenda;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;
import java.util.UUID;

public final class DadosAgenda {
    private DadosAgenda() {}

    public record Revisao(@NotNull @PositiveOrZero Long revisao) {}
    public record Trecho(@Min(1) @Max(7) int diaSemana, @NotNull Tipo tipo,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim) {}
    public record Disponibilidade(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate vigenteDesde,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim,
            @NotNull List<@Valid @NotNull Trecho> faixas) {}
    public record Fixo(@NotNull @PositiveOrZero Long revisao, @NotNull UUID alunoId,
            @Min(1) @Max(7) int diaSemana, @NotNull LocalDate desde, LocalDate ateExclusivo,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim) {}
    public record Alteracao(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate efetivaEm,
            @Min(1) @Max(7) int diaSemana, @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim) {}
    public record Corte(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate efetivaEm) {}
    public record Avulsa(@NotNull @PositiveOrZero Long revisao, @NotNull UUID alunoId,
            @NotNull LocalDate data, @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim,
            Boolean permitirForaDaGrade) {
        public Avulsa { permitirForaDaGrade = Boolean.TRUE.equals(permitirForaDaGrade); }
    }
    public record Destino(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate data,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime fim,
            Boolean permitirForaDaGrade) {
        public Destino { permitirForaDaGrade = Boolean.TRUE.equals(permitirForaDaGrade); }
    }

    public record GradeSemanal(UUID id, LocalDate vigenteDesde, @JsonFormat(pattern = "HH:mm") LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim,
            List<Trecho> faixas) {}
    public record Aula(String ref, UUID id, UUID alunoId, String nome, String cor, LocalDate data,
            @JsonFormat(pattern = "HH:mm") LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim, Estado status, UUID recorrenciaId, UUID remarcadaDeId, UUID destinoId) {}
    public record Bloco(@JsonFormat(pattern = "HH:mm") LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim, String tipo, Aula sessao) {}
    public record Dia(LocalDate data, List<Bloco> blocos) {}
    public record Semana(long revisao, LocalDate hoje, LocalDate inicio, LocalDate fimExclusivo,
            GradeSemanal grade, List<Dia> dias) {}
    public record Lista<T>(long revisao, List<T> itens) {}
    public record GradeSalva(long revisao, GradeSemanal grade) {}
    public record RegraSalva(long revisao, Recorrencia recorrencia) {}
    public record Mudanca(long revisao, Recorrencia anterior, Recorrencia nova) {}
    public record Detalhe(long revisao, Aula sessao) {}
    public record Remarcacao(long revisao, Aula origem, Aula destino) {}
}
