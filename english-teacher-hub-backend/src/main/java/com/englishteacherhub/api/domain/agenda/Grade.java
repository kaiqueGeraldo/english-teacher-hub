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
public class Grade extends DoProfessor {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(name = "vigente_desde", nullable = false)
    private LocalDate vigenteDesde;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime inicio;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime fim;

    public void ajustar(LocalTime inicio, LocalTime fim) {
        this.inicio = inicio;
        this.fim = fim;
    }
}
