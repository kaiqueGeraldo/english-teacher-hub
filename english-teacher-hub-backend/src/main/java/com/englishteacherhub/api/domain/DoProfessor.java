package com.englishteacherhub.api.domain;

import com.englishteacherhub.api.infra.security.ContaAtual;
import jakarta.persistence.*;
import java.util.UUID;
import org.hibernate.annotations.PartitionKey;

@MappedSuperclass
public abstract class DoProfessor {
    @PartitionKey
    @Column(name = "professor_id", nullable = false, updatable = false)
    private UUID professorId;

    @PrePersist
    protected void definirProfessor() {
        professorId = ContaAtual.professorId();
    }
}
