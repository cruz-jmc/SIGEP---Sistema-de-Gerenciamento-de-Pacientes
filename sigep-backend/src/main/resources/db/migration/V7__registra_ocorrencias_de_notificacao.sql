CREATE TABLE ocorrencia_notificacao (
    tipo_notificacao VARCHAR(255) NOT NULL,
    chave_ocorrencia BIGINT NOT NULL,
    PRIMARY KEY (tipo_notificacao, chave_ocorrencia)
);
