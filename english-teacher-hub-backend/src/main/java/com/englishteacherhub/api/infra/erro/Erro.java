package com.englishteacherhub.api.infra.erro;

import java.util.Map;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Erro(String codigo, String mensagem, Map<String, String> campos, java.util.List<Conflito> conflitos) {
    public record Conflito(String data, String inicio, String fim, String motivo) {}
    public Erro(String codigo, String mensagem, Map<String, String> campos) {
        this(codigo, mensagem, campos, null);
    }
    public Erro(String codigo, String mensagem) {
        this(codigo, mensagem, null);
    }

    public static Erro naoAutorizado() {
        return new Erro("NAO_AUTORIZADO", "Sessão ausente ou expirada.");
    }
}
