package com.englishteacherhub.api.domain.agenda;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;
import java.util.UUID;

public final class DadosAgenda {
    private DadosAgenda() {}

    public record Cancelamento(@NotNull @PositiveOrZero Long revisao, @Size(max = 300) String motivo) {}
    public record Trecho(@Min(1) @Max(7) int diaSemana, @NotNull Tipo tipo,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim) {}
    public record Disponibilidade(@NotNull @PositiveOrZero Long revisao, LocalDate vigenteDesde,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim,
            // Limite total do payload. Calendario valida o limite de cada dia.
            @NotNull @Size(max = 7 * 5) List<@Valid @NotNull Trecho> faixas) {}
    public record Fixo(@NotNull @PositiveOrZero Long revisao, @NotNull UUID alunoId,
            @Min(1) @Max(7) int diaSemana, @NotNull LocalDate desde, LocalDate ateExclusivo,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim) {}
    public record HorarioFixo(@Min(1) @Max(7) int diaSemana,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim) {}
    public record Lote(@NotNull @PositiveOrZero Long revisao, @NotNull UUID alunoId,
            @NotNull LocalDate desde, LocalDate ateExclusivo,
            @NotEmpty @Size(max = 7) List<@Valid @NotNull HorarioFixo> itens) {}
    public record Alteracao(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate efetivaEm,
            @Min(1) @Max(7) int diaSemana, @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim) {}
    public record Corte(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate efetivaEm) {}
    public record Avulsa(@NotNull @PositiveOrZero Long revisao, @NotNull UUID alunoId,
            @NotNull LocalDate data, @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim,
            Boolean permitirForaDaGrade) {
        public Avulsa { permitirForaDaGrade = Boolean.TRUE.equals(permitirForaDaGrade); }
    }
    public record Destino(@NotNull @PositiveOrZero Long revisao, @NotNull LocalDate data,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @NotNull @JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime fim,
            Boolean permitirForaDaGrade, @Size(max = 300) String motivo) {
        public Destino { permitirForaDaGrade = Boolean.TRUE.equals(permitirForaDaGrade); }
    }

    public record GradeSemanal(UUID id, LocalDate vigenteDesde, @JsonFormat(pattern = "HH:mm") LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim,
            List<Trecho> faixas) {}
    public record Origem(LocalDate data, @JsonFormat(pattern = "HH:mm") LocalTime inicio,
            @JsonFormat(pattern = "HH:mm") LocalTime fim, String motivo) {}
    public record Aula(String ref, UUID id, UUID alunoId, String nome, String cor, LocalDate data,
            @JsonFormat(pattern = "HH:mm") LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim, Estado status, UUID recorrenciaId, UUID remarcadaDeId, UUID destinoId,
            Plano planejamento, Relato registro, boolean temPlanejamento, boolean pendente,
            int remarcacoesCount, List<Origem> origens, String motivo) {}
    public record Bloco(@JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio, @JsonFormat(pattern = "HH:mm") LocalTime fim, String tipo, Aula sessao) {}
    public record Dia(LocalDate data, List<Bloco> blocos) {}
    public record Semana(long revisao, LocalDate hoje, LocalDate inicio, LocalDate fimExclusivo,
            GradeSemanal grade, List<Dia> dias) {}
    public record Lista<T>(long revisao, List<T> itens) {}
    public record GradeSalva(long revisao, GradeSemanal grade) {}
    public record RegraSalva(long revisao, Recorrencia recorrencia) {}
    public record Mudanca(long revisao, Recorrencia anterior, Recorrencia nova) {}
    public record Detalhe(long revisao, Aula sessao) {}
    public record Remarcacao(long revisao, Aula origem, Aula destino) {}

    public enum Categoria { Speaking, Listening, Grammar, Vocabulary, Pronunciation }
    public record Preparacao(@NotNull @PositiveOrZero Long revisao, @NotBlank @Size(max = 150) String tema,
            @Size(max = 5000) String materiais, @Size(max = 5000) String tarefa) {}
    public record Conclusao(@NotNull @PositiveOrZero Long revisao, @NotBlank @Size(max = 5000) String resumo,
            @Size(max = 5000) String avancos, @Size(max = 5000) String dificuldades, @Size(max = 5) List<@NotNull Categoria> categorias) {
        public Conclusao { if (categorias == null) categorias = List.of(); }
    }
    public record Plano(String tema, String materiais, String tarefa) {}
    public record Relato(String resumo, String avancos, String dificuldades, List<Categoria> categorias) {}
    public record Reforco(LocalDate data, String dificuldades, List<Categoria> categorias) {}
    public record Perfil(com.englishteacherhub.api.domain.aluno.Aluno aluno, long revisao, Aula proximaAula,
            List<Reforco> ultimasDificuldades, List<Recorrencia> recorrencias, Contadores contadores,
            List<com.englishteacherhub.api.domain.aluno.EvolucaoNivelRepository.Marco> evolucoesNivel) {}
    public record Contadores(long realizadas, long pendentes, long remarcadas, long canceladas) {}
    public record Historico(List<Aula> itens, int page, int size, long total) {}
    public record Vaga(@JsonFormat(pattern = "HH:mm", lenient = OptBoolean.FALSE) LocalTime inicio,
            @JsonFormat(pattern = "HH:mm") LocalTime fim) {}
    public record DiaLivre(LocalDate data, List<Vaga> faixas) {}
    public record Livres(long revisao, LocalDate inicio, List<DiaLivre> dias, String texto) {}
}
