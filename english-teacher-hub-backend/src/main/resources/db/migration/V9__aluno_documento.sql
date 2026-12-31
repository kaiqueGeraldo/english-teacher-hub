CREATE TABLE aluno_documento (
    id UUID PRIMARY KEY,
    professor_id UUID NOT NULL REFERENCES professor(id),
    aluno_id UUID NOT NULL,
    titulo VARCHAR(120) NOT NULL CHECK (btrim(titulo) <> ''),
    categoria VARCHAR(30) NOT NULL CHECK (categoria IN ('CONTRATO','AUTORIZACAO','COMPROVANTE','MATERIAL','OUTRO')),
    nome_original VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    tamanho_bytes BIGINT NOT NULL CHECK (tamanho_bytes > 0),
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    observacao VARCHAR(300),
    criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    FOREIGN KEY (professor_id, aluno_id) REFERENCES aluno(professor_id, id)
);

CREATE INDEX aluno_documento_por_aluno ON aluno_documento (professor_id, aluno_id, criado_em DESC);
