ALTER TABLE agendamento_sessao
    DROP CONSTRAINT ck_sessao_status,
    ADD COLUMN cancelada_por_absenteismo_legado BOOLEAN NOT NULL DEFAULT FALSE;

-- Preserva a classificação que antes existia apenas no status, inclusive sem motivo.
UPDATE agendamento_sessao
SET status = 'CANCELADA', cancelada_por_absenteismo_legado = TRUE
WHERE status = 'CANCELADA_ABSENTEISMO';

ALTER TABLE agendamento_sessao
    ADD CONSTRAINT ck_sessao_status CHECK (status IN ('AGENDADA', 'CANCELADA'));
