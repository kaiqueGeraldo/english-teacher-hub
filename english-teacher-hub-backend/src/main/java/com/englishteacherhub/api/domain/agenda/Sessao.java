package com.englishteacherhub.api.domain.agenda;

import com.englishteacherhub.api.domain.DoProfessor;
import jakarta.persistence.*;
import lombok.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.*;
import java.util.UUID;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"recorrencia_id", "data"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Sessao extends DoProfessor {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false)
    private UUID id;

    @Column(name = "aluno_id", nullable = false)
    private UUID alunoId;

    @Column(nullable = false)
    private LocalDate data;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime inicio;

    @JsonFormat(pattern = "HH:mm")
    @Column(nullable = false)
    private LocalTime fim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Estado status;

    @Column(name = "recorrencia_id", nullable = true)
    private UUID recorrenciaId;

    @Column(name = "remarcada_de_id", nullable = true, unique = true)
    private UUID remarcadaDeId;

    @Column(name = "motivo", length = 300)
    private String motivo;

    public boolean ocupa() { return status == Estado.AGENDADA || status == Estado.REALIZADA; }

    public String ref() {
        return recorrenciaId == null ? "s_" + id : "r_" + recorrenciaId + "_" + data;
    }

    public void realizar() { status = Estado.REALIZADA; }
    public void cancelar(String motivo) { status = Estado.CANCELADA; this.motivo = motivo; }
    public void remarcar(String motivo) { status = Estado.REMARCADA; this.motivo = motivo; }
}
