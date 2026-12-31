package com.englishteacherhub.api.documento;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/alunos/{alunoId}/documentos")
@RequiredArgsConstructor
class DocumentoController {
    private final DocumentoService servico;

    @GetMapping
    DocumentoService.Lista listar(@PathVariable UUID alunoId) {
        return servico.listar(alunoId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Documento enviar(@PathVariable UUID alunoId, @Valid @ModelAttribute Documento.Envio envio) {
        return servico.enviar(alunoId, envio);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable UUID alunoId, @PathVariable UUID id) {
        servico.excluir(alunoId, id);
    }

    static String disposicao(String modo, String nome) {
        String seguro = nome.replaceAll("[^a-zA-Z0-9._ -]", "_");
        return ContentDisposition.builder(modo).filename(seguro).build().toString();
    }

    @GetMapping("/{id}/download")
    void baixar(@PathVariable UUID alunoId, @PathVariable UUID id,
                @RequestParam(defaultValue = "attachment") @Pattern(regexp = "inline|attachment") String modo,
                HttpServletResponse resposta) throws IOException {
        var objeto = servico.buscar(alunoId, id);
        try (var dados = servico.abrir(objeto)) {
            resposta.setContentType(objeto.tipo());
            resposta.setContentLengthLong(objeto.tamanho());
            resposta.setHeader("Content-Disposition", disposicao(modo, objeto.nome()));
            resposta.setHeader("Cache-Control", "private, no-store");
            resposta.setHeader("X-Content-Type-Options", "nosniff");
            if ("inline".equals(modo)) resposta.setHeader("Content-Security-Policy", "sandbox");
            dados.transferTo(resposta.getOutputStream());
        }
    }
}
