-- A V2 gerou automaticamente o nome do CHECK que envolve as duas datas.
DO $$
DECLARE
    restricao name;
BEGIN
    SELECT conname INTO STRICT restricao FROM pg_constraint
    WHERE conrelid = 'recorrencia'::regclass AND contype = 'c'
      AND pg_get_constraintdef(oid) LIKE '%ate_exclusivo > desde%';
    EXECUTE format('ALTER TABLE recorrencia DROP CONSTRAINT %I', restricao);
END $$;

ALTER TABLE recorrencia ADD CONSTRAINT recorrencia_vigencia
    CHECK (ate_exclusivo >= desde);
