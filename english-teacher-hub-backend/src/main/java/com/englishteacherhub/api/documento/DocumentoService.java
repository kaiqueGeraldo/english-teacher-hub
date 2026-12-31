package com.englishteacherhub.api.documento;

import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.service.agenda.ControleAgenda;
import com.englishteacherhub.api.service.aluno.AlunoService;
import java.io.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.core.exception.SdkException;
import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class DocumentoService {
    private final DocumentoStorage storage;
    private final DocumentoRepository banco;
    private final PoliticaDocumento limites;
    private final AlunoService alunos;
    private final ControleAgenda controle;
    private final TransactionTemplate transacao;

    record Lista(List<Documento> itens, int totalDocumentos, int limiteDocumentos,
                 long bytesUsadosProfessor, long limiteBytesProfessor, long limiteBytesArquivo) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Lista listar(UUID aluno) {
        alunos.consultar(aluno);
        var uso = banco.uso(aluno);
        return new Lista(banco.listar(aluno), uso.quantidade(), limites.aluno(),
                uso.bytes(), limites.professor(), limites.arquivo());
    }

    private ErroApi indisponivel() {
        return new ErroApi(SERVICE_UNAVAILABLE, "STORAGE_INDISPONIVEL", "Armazenamento indisponível. Tente novamente.");
    }

    Documento enviar(UUID aluno, Documento.Envio envio) {
        alunos.consultar(aluno);
        var parte = envio.arquivo();
        var id = UUID.randomUUID();
        String chave = "documentos/" + professorId() + "/" + aluno + "/" + id;
        String tipo;
        try {
            tipo = limites.validar(parte);
            limites.validarCota(banco.uso(aluno), parte.getSize());
            try (var dados = parte.getInputStream()) {
                storage.salvar(chave, dados, parte.getSize(), tipo);
            }
        } catch (IOException | SdkException e) {
            throw indisponivel();
        }
        // O commit também precisa estar dentro do try para compensar falhas tardias.
        try {
            return transacao.execute(status -> {
                controle.travar();
                alunos.consultar(aluno);
                limites.validarCota(banco.uso(aluno), parte.getSize());
                var doc = new Documento(id, envio.titulo().strip(), envio.categoria(), parte.getOriginalFilename(),
                        tipo, parte.getSize(), envio.observacao(), Instant.now());
                banco.inserir(aluno, doc, chave);
                return doc;
            });
        } catch (RuntimeException falha) {
            try {
                storage.excluir(chave);
            } catch (IOException | SdkException limpeza) {
                throw indisponivel();
            }
            throw falha;
        }
    }

    DocumentoRepository.Objeto buscar(UUID aluno, UUID id) {
        return banco.buscar(aluno, id).orElseThrow(() ->
                new ErroApi(NOT_FOUND, "DOCUMENTO_NAO_ENCONTRADO", "Documento não encontrado."));
    }

    InputStream abrir(DocumentoRepository.Objeto objeto) {
        try {
            return storage.abrir(objeto.chave());
        } catch (IOException | SdkException e) {
            throw indisponivel();
        }
    }

    @Transactional
    void excluir(UUID aluno, UUID id) {
        var objeto = buscar(aluno, id);
        banco.excluir(aluno, id);
        try {
            storage.excluir(objeto.chave());
        } catch (IOException | SdkException e) {
            throw indisponivel();
        }
    }
}
