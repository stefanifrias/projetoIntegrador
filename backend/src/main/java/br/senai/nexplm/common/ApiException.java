package br.senai.nexplm.common;

import org.springframework.http.HttpStatus;

/** Erro de regra de negócio que vira uma resposta HTTP com mensagem para a tela. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
