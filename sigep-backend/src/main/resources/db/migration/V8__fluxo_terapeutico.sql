-- A V7 guarda o saldo mutável por profissional, sem histórico completo das
-- reservas. Horários dos turnos, encaminhamento e limite histórico por plano
-- também não podem ser reconstruídos a partir dessas linhas.
DO $$
BEGIN
    IF EXISTS (SELECT FROM cota_mensal) OR EXISTS (SELECT FROM escala_atendimento)
       OR EXISTS (SELECT FROM solicitacao_agendamento) THEN
        RAISE EXCEPTION 'V8: upgrade exige conciliação de cotas, turnos e encaminhamentos legados antes da migração.';
    END IF;
END $$;

-- Restrito à identidade e aos atributos originais da carga da V2. As FKs
-- impedem a eliminação se houver dados de negócio que dependam desse usuário.
DELETE FROM usuario WHERE email = 'admin@sigep.upe.br' AND nome = 'funcionario Teste'
    AND perfil = 'FUNCIONARIO' AND revisao_credenciais = 0 AND criado_por IS NULL
    AND senha_hash = '123456';

ALTER TABLE especialidade ADD COLUMN limite_complementares integer CHECK (limite_complementares >= 0);
ALTER TABLE escala_atendimento
    ADD COLUMN turno varchar(20) NOT NULL,
    ADD COLUMN hora_inicio time NOT NULL,
    ADD COLUMN hora_fim time NOT NULL,
    ADD CHECK (hora_inicio < hora_fim AND pacientes_por_turno > 0 AND vigencia_inicio <= vigencia_fim);

ALTER TABLE solicitacao_agendamento
    ALTER COLUMN grupo DROP NOT NULL,
    ADD COLUMN encaminhado_em date NOT NULL,
    ADD COLUMN turno varchar(20) NOT NULL,
    ADD CONSTRAINT uq_solicitacao_vinculo UNIQUE (id, paciente_id, especialidade_id);
CREATE UNIQUE INDEX uq_solicitacao_pendente ON solicitacao_agendamento(paciente_id,especialidade_id)
    WHERE status_solicitacao = 'PENDENTE';
CREATE TABLE decisao_solicitacao (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitacao_id bigint NOT NULL REFERENCES solicitacao_agendamento,
    revisor_id bigint NOT NULL REFERENCES usuario,
    resultado varchar(20) NOT NULL CHECK (resultado IN ('APROVADA','REJEITADA')),
    registrado_em timestamptz NOT NULL,
    justificativa text
);

ALTER TABLE plano_tratamento
    DROP CONSTRAINT ck_plano_status,
    ADD CHECK (status_plano IN ('ATIVO','CONCLUIDO','CANCELADO_ABSENTEISMO','CANCELADO_MANUAL','ENCERRADO_INCOMPLETO')),
    ADD COLUMN grupo varchar(20) NOT NULL CHECK (grupo IN ('GRUPO_A','GRUPO_B')),
    ADD COLUMN paciente_id bigint NOT NULL,
    ADD COLUMN especialidade_id bigint NOT NULL,
    ADD FOREIGN KEY (solicitacao_id,paciente_id,especialidade_id)
        REFERENCES solicitacao_agendamento(id,paciente_id,especialidade_id),
    ADD COLUMN limite_complementares integer NOT NULL CHECK (limite_complementares >= 0);
CREATE UNIQUE INDEX uq_plano_ativo ON plano_tratamento (paciente_id,especialidade_id) WHERE status_plano='ATIVO';

ALTER TABLE cota_mensal
    ALTER COLUMN profissional_id DROP NOT NULL,
    ADD COLUMN consumo integer NOT NULL DEFAULT 0 CHECK (consumo BETWEEN 0 AND quantidade_cota_limite),
    ADD CHECK (mes_referencia BETWEEN 1 AND 12),
    ADD UNIQUE (especialidade_id,ano_referencia,mes_referencia);

ALTER TABLE agendamento_sessao
    ADD COLUMN natureza varchar(30) NOT NULL DEFAULT 'INICIAL'
        CHECK (natureza IN ('INICIAL','COMPLEMENTAR','SUBSTITUICAO')),
    ADD COLUMN sessao_origem_id bigint REFERENCES agendamento_sessao,
    ADD COLUMN cota_reservada_id bigint REFERENCES cota_mensal,
    ADD COLUMN prazo_atestado timestamptz;
CREATE UNIQUE INDEX uq_sessao_numero_ativo ON agendamento_sessao(plano_id,numero_sessao) WHERE cancelado_em IS NULL;
CREATE TABLE atestado (
    sessao_id bigint PRIMARY KEY REFERENCES agendamento_sessao,
    apresentado_em date NOT NULL,
    registrado_em timestamptz NOT NULL,
    registrado_por bigint NOT NULL REFERENCES usuario,
    notas_administrativas text,
    justificativa_registro_tardio text
);
CREATE TABLE pendencia_tratamento (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sessao_id bigint NOT NULL REFERENCES agendamento_sessao,
    tipo varchar(40) NOT NULL CHECK (tipo IN ('COMPLEMENTAR','SUBSTITUICAO','CORRECAO_PRESENCA')),
    motivo text NOT NULL,
    criada_em timestamptz NOT NULL,
    resolvida_em timestamptz,
    resolvida_por bigint REFERENCES usuario
);
CREATE UNIQUE INDEX uq_pendencia_aberta ON pendencia_tratamento(sessao_id,tipo) WHERE resolvida_em IS NULL;
ALTER TABLE data_disponivel_realocacao ALTER COLUMN cadastrado_por DROP NOT NULL;
CREATE UNIQUE INDEX uq_vaga_disponivel_origem ON data_disponivel_realocacao(agendamento_origem_id) WHERE status='DISPONIVEL';
ALTER TABLE auditoria
    ALTER COLUMN usuario_id DROP NOT NULL,
    ADD COLUMN ator varchar(10) NOT NULL DEFAULT 'USUARIO',
    ADD COLUMN justificativa text,
    ADD CHECK ((ator='USUARIO' AND usuario_id IS NOT NULL) OR (ator='SISTEMA' AND usuario_id IS NULL));
ALTER TABLE notificacao_usuario DROP CONSTRAINT ck_notificacao_tipo,
    ADD COLUMN chave_ocorrencia bigint;
CREATE INDEX ix_notificacao_ocorrencia ON notificacao_usuario(tipo_notificacao,chave_ocorrencia);
