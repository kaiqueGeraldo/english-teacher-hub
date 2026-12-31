package com.englishteacherhub.api.documento;

import java.io.*;

public interface DocumentoStorage {
    void salvar(String chave, InputStream dados, long tamanho, String tipo) throws IOException;
    InputStream abrir(String chave) throws IOException;
    void excluir(String chave) throws IOException;
}
