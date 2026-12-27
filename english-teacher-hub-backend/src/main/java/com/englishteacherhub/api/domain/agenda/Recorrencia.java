package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.DoProfessor;
import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.*;
import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Recorrencia extends DoProfessor {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(name = "aluno_id", nullable = false)
    private UUID alunoId;

    @Column(name = "dia_semana", nullable = false)
    private int diaSemana;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime inicio;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime fim;

    @Column(nullable = false)
    private LocalDate desde;

    @Column(name = "ate_exclusivo", nullable = true)
    private LocalDate ateExclusivo;

    @Column(name = "anterior_id", nullable = true, unique = true)
    private UUID anteriorId;

    public void encerrar(LocalDate data) { ateExclusivo = data; }

    public boolean ocorre(LocalDate data) {
        return data.getDayOfWeek().getValue() == diaSemana && !data.isBefore(desde)
                && (ateExclusivo == null || data.isBefore(ateExclusivo));
    }
}
