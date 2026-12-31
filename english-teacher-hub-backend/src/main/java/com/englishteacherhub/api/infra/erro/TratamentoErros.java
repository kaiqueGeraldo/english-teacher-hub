package com.englishteacherhub.api.infra.erro;

import jakarta.persistence.OptimisticLockException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class TratamentoErros {
    @ExceptionHandler
    ResponseEntity<Erro> dominio(ErroApi erro) {
        return ResponseEntity.status(erro.getStatus()).body(new Erro(erro.getCodigo(), erro.getMessage(),
                null, erro.getConflitos()));
    }

    @ExceptionHandler({org.springframework.dao.DataAccessException.class, jakarta.persistence.PersistenceException.class,
            org.springframework.transaction.TransactionException.class})
    ResponseEntity<Erro> persistencia() {
        return ResponseEntity.internalServerError().body(new Erro("ERRO_INTERNO", "Não foi possível concluir a operação."));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    ResponseEntity<Erro> concorrencia() {
        return dominio(ErroApi.versaoDesatualizada());
    }

    @ExceptionHandler
    ResponseEntity<Erro> campos(MethodArgumentNotValidException erro) {
        Map<String, String> campos = new LinkedHashMap<>();
        erro.getFieldErrors().forEach(campo -> campos.putIfAbsent(campo.getField(), campo.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new Erro("DADOS_INVALIDOS", "Confira os campos informados.", campos));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<Erro> tamanho() {
        return ResponseEntity.status(413).body(new Erro("ARQUIVO_GRANDE", "O arquivo excede o limite permitido."));
    }

    @ExceptionHandler({org.springframework.web.multipart.MultipartException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class, HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, HandlerMethodValidationException.class})
    ResponseEntity<Erro> formato() {
        return ResponseEntity.badRequest().body(new Erro("FORMATO_INVALIDO", "Confira o formato dos dados."));
    }
}
