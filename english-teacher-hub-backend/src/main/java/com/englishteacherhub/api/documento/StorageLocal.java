package com.englishteacherhub.api.documento;

import java.io.*;
import java.nio.file.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local")
class StorageLocal implements DocumentoStorage {
    private final Path raiz;

    StorageLocal(@Value("${app.storage.local.dir}") Path dir) throws IOException {
        raiz = Files.createDirectories(dir).toRealPath();
    }

    private Path caminho(String chave) throws IOException {
        if (!chave.matches("documentos(/[a-f0-9-]{36}){3}")) throw new IOException("Chave inválida");
        Path atual = raiz;
        for (String parte : chave.split("/")) {
            atual = atual.resolve(parte);
            if (Files.isSymbolicLink(atual)) throw new IOException("Link inválido");
        }
        return atual;
    }

    public void salvar(String chave, InputStream dados, long tamanho, String tipo) throws IOException {
        var destino = caminho(chave);
        Files.createDirectories(destino.getParent());
        var temp = Files.createTempFile(destino.getParent(), "upload-", ".tmp");
        try {
            Files.copy(dados, temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, destino);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public InputStream abrir(String chave) throws IOException {
        return Files.newInputStream(caminho(chave), LinkOption.NOFOLLOW_LINKS);
    }

    public void excluir(String chave) throws IOException {
        Files.deleteIfExists(caminho(chave));
    }
}
