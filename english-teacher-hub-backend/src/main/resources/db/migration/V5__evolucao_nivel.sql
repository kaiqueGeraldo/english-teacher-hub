CREATE TABLE evolucao_nivel (
    id UUID PRIMARY KEY,
    aluno_id UUID NOT NULL REFERENCES aluno(id) ON DELETE CASCADE,
    nivel_anterior VARCHAR(2) NOT NULL CHECK (nivel_anterior IN ('A1','A2','B1','B2','C1','C2')),
    nivel_novo VARCHAR(2) NOT NULL CHECK (nivel_novo IN ('A1','A2','B1','B2','C1','C2')),
    data_mudanca DATE NOT NULL DEFAULT ((CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo')::date),
    observacao VARCHAR(500),
    criado_em TIMESTAMPTZ NOT NULL,
    CONSTRAINT niveis_distintos CHECK (nivel_anterior <> nivel_novo)
);

CREATE INDEX evolucao_nivel_por_aluno ON evolucao_nivel (aluno_id, data_mudanca DESC, criado_em DESC);
