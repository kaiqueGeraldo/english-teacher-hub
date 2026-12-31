package com.englishteacherhub.api.documento;

import java.time.Instant;
import java.util.UUID;
import jakarta.validation.constraints.*;
import org.springframework.web.multipart.MultipartFile;

record Documento(UUID id, String titulo, Categoria categoria, String nomeOriginal,
                 String contentType, long tamanhoBytes, String observacao, Instant criadoEm) {
    enum Categoria { CONTRATO, AUTORIZACAO, COMPROVANTE, MATERIAL, OUTRO }

    record Envio(@NotNull MultipartFile arquivo, @NotBlank @Size(max = 120) String titulo,
                 @NotNull Categoria categoria, @Size(max = 300) String observacao) {}
}
