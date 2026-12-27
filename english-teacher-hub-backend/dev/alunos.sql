-- Somente desenvolvimento após V7. Use psql -v demo_senha=... para definir a senha inicial.
-- Sem a variável, a senha aleatória pode ser redefinida pelo ADMIN.
\if :{?demo_senha}
\else
SELECT gen_random_uuid()::text AS demo_senha \gset
\endif
BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
INSERT INTO professor (id, nome, email, senha_hash, papel)
VALUES ('00000000-0000-4000-b000-000000000001', 'Professor Demo', 'demo@example.invalid',
        crypt(:'demo_senha', gen_salt('bf', 12)), 'PROFESSOR')
ON CONFLICT (id) DO NOTHING;
INSERT INTO agenda (professor_id) VALUES ('00000000-0000-4000-b000-000000000001') ON CONFLICT DO NOTHING;
SELECT professor_id FROM agenda WHERE professor_id = '00000000-0000-4000-b000-000000000001' FOR UPDATE;
-- IDs estáveis permitem repetir a carga sem sobrescrever alterações.
INSERT INTO aluno (professor_id, id, nome, whatsapp, email, nivel, objetivo, cor, status, versao)
SELECT '00000000-0000-4000-b000-000000000001', ('00000000-0000-4000-a000-' || lpad(n::text, 12, '0'))::uuid,
       nome, CASE WHEN n = 13 THEN '+12025550123' END, 'demo' || n || '@example.invalid', nivel, objetivo, cor, status, 0
FROM (VALUES
    (1, 'Ana Aurora', 'A1', 'Apresentar-se em inglês', '#F3B57B', 'ATIVO'),
    (2, 'Bento Brisa', 'B1', 'Conversar em viagens', '#B79AF0', 'ATIVO'),
    (3, 'Clara Céu', 'C1', 'Preparar uma palestra', '#75BE9B', 'PAUSADO'),
    (4, 'Davi Duna', 'A2', 'Ler contos', '#B79AF0', 'ATIVO'),
    (5, 'Elisa Estrela', 'B2', 'Participar de reuniões', '#F3B57B', 'INATIVO'),
    (6, 'Fábio Farol', 'C2', 'Revisar textos técnicos', '#75BE9B', 'ATIVO'),
    (7, 'Gabi Garoa', 'B1', 'Contar histórias', '#F3B57B', 'ATIVO'),
    (8, 'Hugo Horizonte', 'A2', 'Pedir informações', '#B79AF0', 'PAUSADO'),
    (9, 'Iara Ilha', 'B2', 'Escrever e-mails', '#75BE9B', 'ATIVO'),
    (10, 'Júlio Jardim', 'C1', 'Debater atualidades', '#F3B57B', 'ATIVO'),
    (11, 'Lia Lua', 'A1', 'Falar sobre a rotina', '#B79AF0', 'INATIVO'),
    (12, 'Mauro Mar', 'B1', 'Entender filmes', '#75BE9B', 'ATIVO'),
    (13, 'Lara Nogueira', 'A2', 'Conversação', '#9870D9', 'ATIVO'),
    (14, 'Bruno Seixas', 'B2', 'Viajar', '#43AB91', 'ATIVO')
) AS demo(n, nome, nivel, objetivo, cor, status)
ON CONFLICT (id) DO NOTHING;

DO $$
DECLARE
    docente uuid := '00000000-0000-4000-b000-000000000001';
    hoje date := (now() AT TIME ZONE 'America/Sao_Paulo')::date;
    domingo date := hoje - extract(dow FROM hoje)::int;
    aula uuid;
    proxima record;
    modelo uuid := gen_random_uuid();
    lara uuid := '00000000-0000-4000-a000-000000000013';
    bruno uuid := '00000000-0000-4000-a000-000000000014';
BEGIN
    IF EXISTS (SELECT 1 FROM grade WHERE professor_id = docente) THEN RETURN; END IF;
    INSERT INTO grade (professor_id, id, vigente_desde, inicio, fim) VALUES (docente, modelo, DATE '2020-01-01', '07:00', '21:00');
    INSERT INTO faixa (id, grade_id, dia_semana, inicio, fim, tipo)
    SELECT gen_random_uuid(), modelo, dia, inicio, fim, tipo
    FROM generate_series(1,5) AS dias(dia)
    CROSS JOIN (VALUES (time '07:00', time '11:00', 'LIVRE'),
                       (time '11:00', time '12:30', 'INTERVALO'),
                       (time '12:30', time '21:00', 'LIVRE')) AS trechos(inicio, fim, tipo);
    INSERT INTO recorrencia (professor_id, id, aluno_id, dia_semana, inicio, fim, desde) VALUES
        (docente, gen_random_uuid(), lara, 3, '19:00', '20:00', domingo),
        (docente, gen_random_uuid(), lara, 5, '20:00', '21:00', domingo),
        (docente, gen_random_uuid(), bruno, 2, '08:00', '09:30', domingo);
    INSERT INTO sessao (professor_id, id, aluno_id, data, inicio, fim, status)
        VALUES (docente, gen_random_uuid(), bruno, domingo + 4, '14:00', '16:00', 'AGENDADA');
    FOR i IN 1..2 LOOP
        aula := gen_random_uuid();
        INSERT INTO sessao (professor_id, id, aluno_id, data, inicio, fim, status)
            VALUES (docente, aula, lara, domingo - i * 7 + 3, '19:00', '20:00', 'REALIZADA');
        INSERT INTO registro VALUES (aula,
            CASE i WHEN 1 THEN 'Simulação de entrevista' ELSE 'Relato de viagem' END,
            CASE i WHEN 1 THEN 'Respondeu sem roteiro' ELSE 'Usou conectores de tempo' END,
            CASE i WHEN 1 THEN 'Rever perguntas com did' ELSE 'Distinguir sons finais de verbos no passado' END);
        INSERT INTO registro_categoria VALUES (aula, CASE i WHEN 1 THEN 'Grammar' ELSE 'Pronunciation' END);
    END LOOP;
    aula := gen_random_uuid();
    SELECT r.id, r.inicio, r.fim, domingo + r.dia_semana + deslocamento AS data
        INTO proxima
        FROM recorrencia r CROSS JOIN (VALUES (0), (7)) AS semanas(deslocamento)
        WHERE r.professor_id = docente AND r.aluno_id = lara AND domingo + r.dia_semana + deslocamento + r.inicio
            > (now() AT TIME ZONE 'America/Sao_Paulo')
        ORDER BY data LIMIT 1;
    INSERT INTO sessao (professor_id, id, aluno_id, data, inicio, fim, status, recorrencia_id)
        VALUES (docente, aula, lara, proxima.data, proxima.inicio, proxima.fim, 'AGENDADA', proxima.id);
    INSERT INTO planejamento VALUES (aula, 'Perguntas sobre o fim de semana',
        'Diálogo em duplas https://example.invalid/dialogo', 'Preparar cinco perguntas no passado.');
    UPDATE agenda SET revisao = revisao + 1 WHERE professor_id = docente;
END;
$$;
COMMIT;
