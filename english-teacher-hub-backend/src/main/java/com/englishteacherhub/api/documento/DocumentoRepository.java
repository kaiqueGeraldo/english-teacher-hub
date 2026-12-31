package com.englishteacherhub.api.documento;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;

@Repository
@RequiredArgsConstructor
class DocumentoRepository {
    private final JdbcTemplate jdbc;

    record Uso(int quantidade, long bytes) {}
    record Objeto(String chave, String nome, String tipo, long tamanho) {}

    Uso uso(UUID aluno) {
        return jdbc.queryForObject("""
                select count(*) filter (where aluno_id = ?), coalesce(sum(tamanho_bytes), 0)
                from aluno_documento where professor_id = ?
                """, (rs, i) -> new Uso(rs.getInt(1), rs.getLong(2)), aluno, professorId());
    }

    List<Documento> listar(UUID aluno) {
        return jdbc.query("""
                select id, titulo, categoria, nome_original, content_type, tamanho_bytes, observacao, criado_em
                from aluno_documento where professor_id = ? and aluno_id = ? order by criado_em desc, id
                """, (rs, i) -> new Documento(rs.getObject(1, UUID.class), rs.getString(2),
                Documento.Categoria.valueOf(rs.getString(3)), rs.getString(4), rs.getString(5),
                rs.getLong(6), rs.getString(7), rs.getTimestamp(8).toInstant()), professorId(), aluno);
    }

    Optional<Objeto> buscar(UUID aluno, UUID id) {
        return jdbc.query("""
                select storage_key, nome_original, content_type, tamanho_bytes from aluno_documento
                where professor_id = ? and aluno_id = ? and id = ?
                """, (rs, i) -> new Objeto(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)),
                professorId(), aluno, id).stream().findFirst();
    }

    void inserir(UUID aluno, Documento doc, String chave) {
        jdbc.update("""
                insert into aluno_documento (professor_id, aluno_id, id, titulo, categoria, nome_original,
                    content_type, tamanho_bytes, observacao, criado_em, storage_key)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, professorId(), aluno, doc.id(), doc.titulo(), doc.categoria().name(), doc.nomeOriginal(),
                doc.contentType(), doc.tamanhoBytes(), doc.observacao(), java.sql.Timestamp.from(doc.criadoEm()), chave);
    }

    void excluir(UUID aluno, UUID id) {
        jdbc.update("delete from aluno_documento where professor_id = ? and aluno_id = ? and id = ?",
                professorId(), aluno, id);
    }
}
