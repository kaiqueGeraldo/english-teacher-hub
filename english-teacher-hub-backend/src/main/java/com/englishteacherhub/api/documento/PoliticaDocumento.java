package com.englishteacherhub.api.documento;

import com.englishteacherhub.api.infra.erro.ErroApi;
import java.io.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import static org.springframework.http.HttpStatus.*;

@Component
record PoliticaDocumento(@Value("${app.documentos.arquivo}") long arquivo,
                         @Value("${app.documentos.aluno}") int aluno,
                         @Value("${app.documentos.professor}") long professor) {
    void validarCota(DocumentoRepository.Uso uso, long tamanho) {
        if (uso.quantidade() >= aluno || tamanho > professor - uso.bytes())
            throw new ErroApi(CONFLICT, "COTA_EXCEDIDA", "Limite de documentos ou de armazenamento atingido.");
    }

    String validar(MultipartFile parte) throws IOException {
        if (parte.getSize() > arquivo)
            throw new ErroApi(CONTENT_TOO_LARGE, "ARQUIVO_GRANDE", "Arquivo acima do limite permitido.");
        String assinatura;
        try (var entrada = parte.getInputStream()) {
            assinatura = HexFormat.of().formatHex(entrada.readNBytes(8));
        }
        String nome = Objects.toString(parte.getOriginalFilename(), "").toLowerCase(Locale.ROOT);
        String tipo = parte.getContentType();
        if (nome.length() <= 255 && nome.indexOf(0) < 0) {
            if (assinatura.startsWith("255044462d") && nome.endsWith(".pdf") && "application/pdf".equals(tipo))
                return "application/pdf";
            if (assinatura.startsWith("ffd8ff") && (nome.endsWith(".jpg") || nome.endsWith(".jpeg"))
                    && "image/jpeg".equals(tipo)) return "image/jpeg";
            if (assinatura.equals("89504e470d0a1a0a") && nome.endsWith(".png") && "image/png".equals(tipo))
                return "image/png";
        }
        throw new ErroApi(BAD_REQUEST, "ARQUIVO_INVALIDO", "Selecione um PDF, JPG ou PNG válido.");
    }
}
