package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.aluno.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DadosAlunoTest {
    @Test void limitesEFormatoInternacional() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var v = factory.getValidator();
            for (var numero : java.util.List.of("11999999999", "+0123456789", "+1234567", "+1234567890123456", "+55 11999999999"))
                assertFalse(v.validateValue(DadosAluno.class, "whatsapp", numero).isEmpty());
            var texto = "x".repeat(5000);
            var plano = new com.englishteacherhub.api.domain.agenda.DadosAgenda.Preparacao(1L, "t".repeat(151), texto, texto + "x");
            var registro = new com.englishteacherhub.api.domain.agenda.DadosAgenda.Conclusao(1L, texto, texto + "x", texto, null);
            assertEquals(2, v.validate(plano).size());
            assertEquals(1, v.validate(registro).size());
        }
    }

    @Test
    void validaContatoEFormatoDaCor() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var invalido = new DadosAluno("Nome", " ", "", Nivel.A1, "Objetivo", "azul",
                    StatusAluno.ATIVO, null, null, null, null, null, null, null, false, null, null, null, null);
            var valido = new DadosAluno(" Nome ", "+12025550123", "", Nivel.A1, "Objetivo", "#abcdef",
                    StatusAluno.ATIVO, " ", null, null, null, null, null, null, false, null, null, null, null);
            assertEquals(java.util.Set.of("cor", "contato"), validator.validate(invalido).stream()
                    .map(erro -> erro.getPropertyPath().toString()).collect(java.util.stream.Collectors.toSet()));
            assertTrue(validator.validate(valido).isEmpty());
            assertEquals("Nome", valido.nome());
            assertNull(valido.observacoes());
            assertNull(valido.email());
        }
    }
}
