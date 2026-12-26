CREATE TABLE planejamento (
    sessao_id uuid PRIMARY KEY REFERENCES sessao,
    tema text NOT NULL CHECK (btrim(tema) <> ''),
    materiais text,
    tarefa text
);

CREATE TABLE registro (
    sessao_id uuid PRIMARY KEY REFERENCES sessao,
    resumo text NOT NULL CHECK (btrim(resumo) <> ''),
    avancos text,
    dificuldades text
);

CREATE TABLE registro_categoria (
    sessao_id uuid NOT NULL REFERENCES registro,
    categoria varchar(13) NOT NULL CHECK (categoria IN
        ('Speaking', 'Listening', 'Grammar', 'Vocabulary', 'Pronunciation')),
    PRIMARY KEY (sessao_id, categoria)
);
