package br.edu.upe.sigep.event;

import br.edu.upe.sigep.enums.TipoNotificacao;

/** A chave identifica a decisão, a pendência ou a operação que originou o aviso. */
public record MovimentoClinico(TipoNotificacao tipo, Long chave, Long solicitante, Long plano, String mensagem) {}
