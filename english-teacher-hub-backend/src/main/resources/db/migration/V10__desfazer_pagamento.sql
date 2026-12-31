ALTER TABLE professor
    ADD COLUMN pagamento_id uuid,
    ADD COLUMN vencimento_anterior date,
    ADD COLUMN pagamento_anterior_em timestamptz,
    ADD CONSTRAINT professor_reversao_pagamento CHECK (
        (pagamento_id IS NULL AND vencimento_anterior IS NULL AND pagamento_anterior_em IS NULL)
        OR (pagamento_id IS NOT NULL AND papel = 'PROFESSOR' AND plano <> 'ISENTO' AND ultimo_pagamento_em IS NOT NULL)
    );
