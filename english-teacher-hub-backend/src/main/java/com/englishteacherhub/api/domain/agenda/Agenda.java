package com.englishteacherhub.api.domain.agenda;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Agenda {
    @Id
    @Column(nullable = false)
    private Long id;

    @Column(nullable = false)
    private long revisao;

    public long avancar() { return ++revisao; }
}
