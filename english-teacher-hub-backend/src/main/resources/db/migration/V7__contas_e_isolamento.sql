-- A conta legada conserva o domínio. O ADMIN é provisionado separadamente.
ALTER TABLE professor DROP CONSTRAINT professor_id_check;
ALTER TABLE professor ALTER COLUMN id TYPE uuid USING gen_random_uuid(),
    DROP CONSTRAINT professor_email_key,
    ADD COLUMN nome varchar(120),
    ADD COLUMN papel varchar(15) CHECK (papel IN ('ADMIN','PROFESSOR')),
    ADD COLUMN ativo boolean NOT NULL DEFAULT true,
    ADD COLUMN precisa_trocar_senha boolean NOT NULL DEFAULT false,
    ADD COLUMN criado_em timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN atualizado_em timestamptz NOT NULL DEFAULT now();
UPDATE professor SET nome = 'Professor', papel = 'PROFESSOR';
ALTER TABLE professor ALTER COLUMN nome SET NOT NULL, ALTER COLUMN papel SET NOT NULL,
    ALTER COLUMN id SET DEFAULT gen_random_uuid(), ADD UNIQUE (id, papel);
CREATE UNIQUE INDEX professor_email_ci ON professor (lower(email));

-- Banco carregado por SQL antes do primeiro login, sem conta para assumir os dados.
INSERT INTO professor (nome, email, senha_hash, papel, ativo, precisa_trocar_senha)
SELECT 'Professor legado', 'legado@example.invalid', '!', 'PROFESSOR', false, true
WHERE NOT EXISTS (SELECT FROM professor)
  AND (EXISTS (SELECT FROM aluno) OR EXISTS (SELECT FROM grade));

INSERT INTO agenda (id) SELECT 1 WHERE EXISTS (SELECT FROM professor) AND NOT EXISTS (SELECT FROM agenda);
DELETE FROM agenda WHERE NOT EXISTS (SELECT FROM professor);
ALTER TABLE agenda DROP COLUMN id,
    ADD COLUMN professor_id uuid,
    ADD COLUMN papel varchar(15) GENERATED ALWAYS AS ('PROFESSOR'::varchar(15)) STORED;
UPDATE agenda SET professor_id = (SELECT id FROM professor);
ALTER TABLE agenda ADD PRIMARY KEY (professor_id),
    ADD FOREIGN KEY (professor_id, papel) REFERENCES professor(id, papel);

ALTER TABLE grade ADD COLUMN professor_id uuid;
ALTER TABLE aluno ADD COLUMN professor_id uuid;
ALTER TABLE recorrencia ADD COLUMN professor_id uuid;
ALTER TABLE sessao ADD COLUMN professor_id uuid;
UPDATE grade SET professor_id = (SELECT id FROM professor);
UPDATE aluno SET professor_id = (SELECT id FROM professor);
UPDATE recorrencia SET professor_id = (SELECT id FROM professor);
UPDATE sessao SET professor_id = (SELECT id FROM professor);

ALTER TABLE grade DROP CONSTRAINT grade_vigente_desde_key,
    DROP CONSTRAINT grade_vigente_desde_check,
    ADD CHECK (vigente_desde = DATE '2020-01-01' OR extract(isodow FROM vigente_desde) = 7),
    ALTER COLUMN professor_id SET NOT NULL,
    ADD FOREIGN KEY (professor_id) REFERENCES professor,
    ADD FOREIGN KEY (professor_id) REFERENCES agenda,
    ADD UNIQUE (professor_id, vigente_desde);
CREATE INDEX faixa_grade_dia ON faixa (grade_id, dia_semana, inicio);

ALTER TABLE aluno ALTER COLUMN professor_id SET NOT NULL,
    ADD FOREIGN KEY (professor_id) REFERENCES professor,
    ADD FOREIGN KEY (professor_id) REFERENCES agenda,
    ADD UNIQUE (professor_id, id);
DROP INDEX aluno_nome_id;
CREATE INDEX aluno_nome_id ON aluno (professor_id, nome, id);
CREATE INDEX aluno_status ON aluno (professor_id, status, nome, id);

ALTER TABLE recorrencia ALTER COLUMN professor_id SET NOT NULL,
    ADD FOREIGN KEY (professor_id) REFERENCES professor,
    ADD FOREIGN KEY (professor_id) REFERENCES agenda,
    ADD UNIQUE (professor_id, id),
    DROP CONSTRAINT recorrencia_aluno_id_fkey,
    DROP CONSTRAINT recorrencia_anterior_id_fkey,
    ADD FOREIGN KEY (professor_id, aluno_id) REFERENCES aluno(professor_id, id),
    ADD FOREIGN KEY (professor_id, anterior_id) REFERENCES recorrencia(professor_id, id);
DROP INDEX recorrencia_dia_vigencia, recorrencia_aluno;
CREATE INDEX recorrencia_vigencia_por_professor ON recorrencia (professor_id, desde, dia_semana, inicio);
CREATE INDEX recorrencia_aluno ON recorrencia (professor_id, aluno_id, desde);

ALTER TABLE sessao ALTER COLUMN professor_id SET NOT NULL,
    ADD FOREIGN KEY (professor_id) REFERENCES professor,
    ADD FOREIGN KEY (professor_id) REFERENCES agenda,
    ADD UNIQUE (professor_id, id),
    DROP CONSTRAINT sessao_aluno_id_fkey,
    DROP CONSTRAINT sessao_recorrencia_id_fkey,
    DROP CONSTRAINT sessao_remarcada_de_id_fkey,
    ADD FOREIGN KEY (professor_id, aluno_id) REFERENCES aluno(professor_id, id),
    ADD FOREIGN KEY (professor_id, recorrencia_id) REFERENCES recorrencia(professor_id, id),
    ADD FOREIGN KEY (professor_id, remarcada_de_id) REFERENCES sessao(professor_id, id),
    DROP CONSTRAINT sessao_sem_sobreposicao,
    ADD CONSTRAINT sessao_sem_sobreposicao EXCLUDE USING gist
        (professor_id WITH =, tsrange(data + inicio, data + fim, '[)') WITH &&)
        WHERE (status IN ('AGENDADA','REALIZADA'));
DROP INDEX sessao_data, sessao_aluno_data;
CREATE INDEX sessao_data ON sessao (professor_id, data, inicio);
CREATE INDEX sessao_aluno_data ON sessao (professor_id, aluno_id, data, inicio);
