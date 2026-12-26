CREATE TABLE professor (
    id bigint PRIMARY KEY CHECK (id = 1),
    email varchar(254) NOT NULL UNIQUE,
    senha_hash varchar(60) NOT NULL
);

CREATE TABLE agenda (
    id bigint PRIMARY KEY CHECK (id = 1),
    revisao bigint NOT NULL DEFAULT 0 CHECK (revisao >= 0)
);
INSERT INTO agenda (id) VALUES (1);

CREATE TABLE aluno (
    id uuid PRIMARY KEY,
    nome varchar(150) NOT NULL CHECK (btrim(nome) <> ''),
    whatsapp varchar(30),
    email varchar(254),
    nivel varchar(2) NOT NULL CHECK (nivel IN ('A1','A2','B1','B2','C1','C2')),
    objetivo varchar(1000) NOT NULL CHECK (btrim(objetivo) <> ''),
    cor varchar(7) NOT NULL CHECK (cor ~ '^#[a-fA-F0-9]{6}$'),
    status varchar(10) NOT NULL CHECK (status IN ('ATIVO','PAUSADO','INATIVO')),
    observacoes varchar(5000),
    observacoes_combinado varchar(5000),
    versao bigint NOT NULL DEFAULT 0 CHECK (versao >= 0),
    CONSTRAINT aluno_contato CHECK (coalesce(btrim(whatsapp), '') <> '' OR coalesce(btrim(email), '') <> '')
);
CREATE INDEX aluno_nome_id ON aluno (nome, id);
