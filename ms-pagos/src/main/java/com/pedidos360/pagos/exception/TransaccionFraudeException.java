package com.pedidos360.pagos.exception;

import com.pedidos360.pagos.model.AlertaFraude;

public class TransaccionFraudeException extends RuntimeException {
    private final transient AlertaFraude alerta;

    public TransaccionFraudeException(String message) {
        this(message, null);
    }

    public TransaccionFraudeException(String message, AlertaFraude alerta) {
        super(message);
        this.alerta = alerta;
    }

    public AlertaFraude getAlerta() {
        return alerta;
    }
}
