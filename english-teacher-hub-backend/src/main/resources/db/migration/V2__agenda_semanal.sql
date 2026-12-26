CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE grade (
    id uuid PRIMARY KEY,
    vigente_desde date NOT NULL UNIQUE CHECK (extract(isodow FROM vigente_desde) = 7),
    inicio time NOT NULL,
    fim time NOT NULL,
    CHECK (inicio < fim AND fim < time '24:00'
        AND extract(epoch FROM inicio) % 1800 = 0 AND extract(epoch FROM fim) % 1800 = 0)
);

CREATE TABLE faixa (
    id uuid PRIMARY KEY,
    grade_id uuid NOT NULL REFERENCES grade,
    dia_semana integer NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    inicio time NOT NULL,
    fim time NOT NULL,
    CHECK (inicio < fim AND fim < time '24:00'
        AND extract(epoch FROM inicio) % 1800 = 0 AND extract(epoch FROM fim) % 1800 = 0),
    tipo varchar(10) NOT NULL CHECK (tipo IN ('LIVRE','INTERVALO','BLOQUEADO')),
    EXCLUDE USING gist (grade_id WITH =, dia_semana WITH =,
        int4range(extract(epoch FROM inicio)::int, extract(epoch FROM fim)::int, '[)') WITH &&)
);

CREATE TABLE recorrencia (
    id uuid PRIMARY KEY,
    aluno_id uuid NOT NULL REFERENCES aluno,
    dia_semana integer NOT NULL CHECK (dia_semana BETWEEN 1 AND 7),
    inicio time NOT NULL,
    fim time NOT NULL,
    CHECK (inicio < fim AND fim < time '24:00'
        AND extract(epoch FROM inicio) % 1800 = 0 AND extract(epoch FROM fim) % 1800 = 0),
    desde date NOT NULL,
    ate_exclusivo date CHECK (ate_exclusivo > desde),
    anterior_id uuid UNIQUE REFERENCES recorrencia
);
CREATE INDEX recorrencia_dia_vigencia ON recorrencia (dia_semana, desde, ate_exclusivo);
CREATE INDEX recorrencia_aluno ON recorrencia (aluno_id);

CREATE TABLE sessao (
    id uuid PRIMARY KEY,
    aluno_id uuid NOT NULL REFERENCES aluno,
    data date NOT NULL,
    inicio time NOT NULL,
    fim time NOT NULL,
    CHECK (inicio < fim AND fim < time '24:00'
        AND extract(epoch FROM inicio) % 1800 = 0 AND extract(epoch FROM fim) % 1800 = 0),
    status varchar(10) NOT NULL CHECK (status IN ('AGENDADA','REALIZADA','REMARCADA','CANCELADA')),
    recorrencia_id uuid REFERENCES recorrencia,
    remarcada_de_id uuid UNIQUE REFERENCES sessao,
    CHECK (recorrencia_id IS NULL OR remarcada_de_id IS NULL),
    UNIQUE (recorrencia_id, data),
    CONSTRAINT sessao_sem_sobreposicao EXCLUDE USING gist
        (tsrange(data + inicio, data + fim, '[)') WITH &&)
        WHERE (status IN ('AGENDADA','REALIZADA'))
);
CREATE INDEX sessao_data ON sessao (data);
CREATE INDEX sessao_aluno_data ON sessao (aluno_id, data);
