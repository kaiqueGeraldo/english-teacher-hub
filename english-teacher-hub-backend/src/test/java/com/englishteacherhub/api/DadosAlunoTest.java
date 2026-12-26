package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.aluno.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DadosAlunoTest {
    @Test
    void validaContatoEFormatoDaCor() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var invalido = new DadosAluno("Nome", " ", "", Nivel.A1, "Objetivo", "azul",
                    StatusAluno.ATIVO, null, null, null);
            var valido = new DadosAluno(" Nome ", "123456789", "", Nivel.A1, "Objetivo", "#abcdef",
                    StatusAluno.ATIVO, " ", null, null);
            assertEquals(2, validator.validate(invalido).size());
            assertTrue(validator.validate(valido).isEmpty());
            assertEquals("Nome", valido.nome());
            assertNull(valido.observacoes());
            assertNull(valido.email());
        }
    }
}
