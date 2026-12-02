package br.edu.upe.sigep.exception;

public class NotificacaoNaoEncontradaException extends RuntimeException {

    public NotificacaoNaoEncontradaException() {
        super("Notificação não encontrada.");
    }
}
