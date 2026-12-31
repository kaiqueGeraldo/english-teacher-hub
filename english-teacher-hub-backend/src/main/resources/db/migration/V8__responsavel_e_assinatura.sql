ALTER TABLE aluno
    ADD COLUMN menor_de_idade boolean NOT NULL DEFAULT false,
    ADD COLUMN responsavel_nome varchar(120),
    ADD COLUMN responsavel_parentesco varchar(60),
    ADD COLUMN responsavel_whatsapp varchar(30),
    ADD COLUMN responsavel_email varchar(160),
    DROP CONSTRAINT aluno_contato;

ALTER TABLE aluno ADD CONSTRAINT aluno_contato CHECK (
    CASE WHEN menor_de_idade THEN
        coalesce(btrim(responsavel_nome), '') <> '' AND
        (coalesce(btrim(responsavel_whatsapp), '') <> '' OR coalesce(btrim(responsavel_email), '') <> '')
    ELSE
        (coalesce(btrim(whatsapp), '') <> '' OR coalesce(btrim(email), '') <> '') AND
        responsavel_nome IS NULL AND responsavel_parentesco IS NULL AND
        responsavel_whatsapp IS NULL AND responsavel_email IS NULL
    END
);

ALTER TABLE professor
    ADD COLUMN plano varchar(20) NOT NULL DEFAULT 'PADRAO' CHECK (plano IN ('FUNDADOR','PADRAO','ISENTO')),
    ADD COLUMN valor_mensal numeric(10,2) NOT NULL DEFAULT 0.00 CHECK (valor_mensal >= 0),
    ADD COLUMN proximo_vencimento date,
    ADD COLUMN ultimo_pagamento_em timestamptz,
    ADD COLUMN observacao_cobranca varchar(300);

UPDATE professor SET plano = 'ISENTO' WHERE papel = 'ADMIN';
