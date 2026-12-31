package com.englishteacherhub.api.documento;

import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.infra.security.ContaAtual;
import com.englishteacherhub.api.service.agenda.ControleAgenda;
import com.englishteacherhub.api.service.aluno.AlunoService;
import java.util.UUID;
import org.springframework.transaction.support.TransactionTemplate;
import static org.mockito.Mockito.*;
import java.io.*;
import java.nio.file.Path;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class DocumentoTest {
    final PoliticaDocumento regras = new PoliticaDocumento(16, 2, 20);

    String validar(String nome, String tipo, String hex) throws IOException {
        return regras.validar(new MockMultipartFile("arquivo", nome, tipo, HexFormat.of().parseHex(hex)));
    }

    @Test void exigeAssinaturaExtensaoETipoCoerentes() throws Exception {
        assertEquals("image/png", validar("a.PNG", "image/png", "89504e470d0a1a0a"));
        assertEquals("image/jpeg", validar("a.jpg", "image/jpeg", "ffd8ff"));
        assertEquals("application/pdf", validar("a.pdf", "application/pdf", "255044462d"));
        for (String hex : new String[]{"", "3c7376673e", "ffd8ff", "25504446", "00".repeat(17)})
            assertThrows(ErroApi.class, () -> validar("a.pdf", "application/pdf", hex));
        assertThrows(ErroApi.class, () -> validar("a.js", "image/jpeg", "ffd8ff"));
        assertThrows(ErroApi.class, () -> validar("a.jpg", "text/html", "ffd8ff"));
    }

    @Test void limitaQuantidadeEBytes() {
        regras.validarCota(new DocumentoRepository.Uso(1, 10), 10);
        assertThrows(ErroApi.class, () -> regras.validarCota(new DocumentoRepository.Uso(2, 2), 1));
        assertThrows(ErroApi.class, () -> regras.validarCota(new DocumentoRepository.Uso(0, 19), 2));
    }

    @Test void compensaFalhaDaTransacao() throws Exception {
        var storage = mock(DocumentoStorage.class);
        var banco = mock(DocumentoRepository.class);
        var transacao = mock(TransactionTemplate.class);
        var aluno = UUID.randomUUID();
        var professor = UUID.randomUUID();
        when(banco.uso(aluno)).thenReturn(new DocumentoRepository.Uso(0, 0));
        when(transacao.execute(any())).thenThrow(new IllegalStateException("commit"));
        var servico = new DocumentoService(storage, banco, regras, mock(AlunoService.class),
                mock(ControleAgenda.class), transacao);
        var arquivo = new MockMultipartFile("arquivo", "x.pdf", "application/pdf", "%PDF-".getBytes());
        var envio = new Documento.Envio(arquivo, "Teste", Documento.Categoria.OUTRO, null);
        try (var contexto = mockStatic(ContaAtual.class)) {
            contexto.when(ContaAtual::professorId).thenReturn(professor);
            assertThrows(IllegalStateException.class, () -> servico.enviar(aluno, envio));
        }
        var chave = org.mockito.ArgumentCaptor.forClass(String.class);
        var ordem = inOrder(storage, transacao);
        ordem.verify(storage).salvar(chave.capture(), any(), eq(5L), eq("application/pdf"));
        assertTrue(chave.getValue().startsWith("documentos/" + professor + "/" + aluno + "/"));
        ordem.verify(transacao).execute(any());
        ordem.verify(storage).excluir(chave.getValue());
    }

    @Test void impedeInjecao() {
        assertEquals("inline; filename=\"___X_Test.pdf\"",
                DocumentoController.disposicao("inline", "\"\r\nX:Test.pdf"));
    }

    @Test void protegeDiretorioEPermiteRepetirExclusao(@TempDir Path dir) throws Exception {
        var local = new StorageLocal(dir);
        assertThrows(IOException.class, () -> local.abrir("../fora"));
        String chave = "documentos" + ("/" + java.util.UUID.randomUUID()).repeat(3);
        local.salvar(chave, new ByteArrayInputStream(new byte[]{42}), 1, "image/png");
        try (var entrada = local.abrir(chave)) { assertEquals(42, entrada.read()); }
        local.excluir(chave);
        local.excluir(chave);
        assertThrows(IOException.class, () -> local.abrir(chave));
    }
}
