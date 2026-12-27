package com.englishteacherhub.api.infra.erro;

import lombok.Getter;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;

@Getter
public class ErroApi extends RuntimeException {
    private final HttpStatus status;
    private final String codigo;
    private List<Erro.Conflito> conflitos;

    public ErroApi comConflito(LocalDate data, LocalTime inicio, LocalTime fim) {
        return comConflito(data, inicio, fim, codigo);
    }

    public ErroApi comConflito(LocalDate data, LocalTime inicio, LocalTime fim, String motivo) {
        if (conflitos == null) conflitos = new ArrayList<>();
        conflitos.add(new Erro.Conflito(data.toString(), inicio.toString(), fim.toString(), motivo));
        return this;
    }

    public ErroApi(HttpStatus status, String codigo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
    }

    public static ErroApi lote(List<String> mensagens, List<ErroApi> falhas) {
        var primeira = falhas.getFirst();
        var erro = new ErroApi(primeira.status, primeira.codigo, String.join(" ", mensagens));
        erro.conflitos = falhas.stream().map(ErroApi::getConflitos).filter(Objects::nonNull)
                .flatMap(List::stream).toList();
        return erro;
    }

    public static ErroApi versaoDesatualizada() {
        return new ErroApi(HttpStatus.CONFLICT, "VERSAO_DESATUALIZADA",
                "Este cadastro mudou. Consulte a versão atual antes de continuar.");
    }
}
