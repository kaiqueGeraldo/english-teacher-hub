package com.englishteacherhub.api.domain.agenda;

import java.util.UUID;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Agenda {
    @Id
    @Column(name = "professor_id", nullable = false)
    private UUID professorId;

    @Column(nullable = false)
    private long revisao;

    public long avancar() { return ++revisao; }
}
