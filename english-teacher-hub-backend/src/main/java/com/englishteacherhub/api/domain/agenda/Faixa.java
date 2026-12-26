package com.englishteacherhub.api.domain.agenda;

import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.*;
import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Faixa {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(name = "grade_id", nullable = false)
    private UUID gradeId;

    @Column(name = "dia_semana", nullable = false)
    private int diaSemana;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime inicio;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime fim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Tipo tipo;
}
