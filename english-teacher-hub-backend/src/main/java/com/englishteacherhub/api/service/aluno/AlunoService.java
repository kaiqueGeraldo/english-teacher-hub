package com.englishteacherhub.api.service.aluno;

import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.service.agenda.ControleAgenda;
import com.englishteacherhub.api.infra.erro.ErroApi;
import static com.englishteacherhub.api.infra.security.ContaAtual.professorId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AlunoService {
    private final AlunoRepository alunos;
    private final ControleAgenda controle;
    private final EvolucaoNivelRepository evolucoes;

    public record Pagina(List<Aluno> itens, int page, int size, long total) {}

    public Pagina listar(String nome, StatusAluno status, int page, int size) {
        var pagina = PageRequest.of(page, size, Sort.by("nome", "id"));
        var resultado = status == null
                ? alunos.findByProfessorIdAndNomeContainingIgnoreCase(professorId(), nome.strip(), pagina)
                : alunos.findByProfessorIdAndNomeContainingIgnoreCaseAndStatus(professorId(), nome.strip(), status, pagina);
        return new Pagina(resultado.getContent(), page, size, resultado.getTotalElements());
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public ControleAgenda.Impacto impacto(UUID id) {
        consultar(id);
        return controle.impacto(id);
    }

    public Aluno consultar(UUID id) {
        return alunos.consultar(id).orElseThrow(() ->
                new ErroApi(HttpStatus.NOT_FOUND, "ALUNO_NAO_ENCONTRADO", "Aluno não encontrado."));
    }

    @Transactional
    public Aluno criar(DadosAluno dados) {
        return alunos.save(new Aluno(dados));
    }

    @Transactional
    public Aluno atualizar(UUID id, DadosAluno dados) {
        var agenda = controle.travar();
        var aluno = validarVersao(id, dados.versao());
        controle.validarAluno(agenda, aluno, dados);
        if (aluno.getNivel() != dados.nivel() && !Boolean.FALSE.equals(dados.registrarEvolucaoNivel())) {
            evolucoes.save(new EvolucaoNivel(id, aluno.getNivel(), dados.nivel(), dados.observacaoNivel(),
                    java.time.Clock.systemUTC().instant()));
        }
        aluno.atualizar(dados);
        alunos.flush();
        return aluno;
    }

    @Transactional
    public void excluir(UUID id, long versao) {
        var agenda = controle.travar();
        var aluno = validarVersao(id, versao);
        if (alunos.possuiDocumentos(professorId(), id)) {
            throw new ErroApi(HttpStatus.CONFLICT, "DOCUMENTOS_VINCULADOS",
                    "Exclua os documentos antes de excluir o aluno ou inative o cadastro.");
        }
        controle.validarExclusao(id);
        alunos.delete(aluno);
        agenda.avancar();
        alunos.flush();
    }

    @Transactional
    public void excluirEvolucao(UUID alunoId, UUID evolucaoId) {
        if (evolucoes.excluir(professorId(), alunoId, evolucaoId) == 0) {
            throw new ErroApi(HttpStatus.NOT_FOUND, "EVOLUCAO_NAO_ENCONTRADA", "Mudança de nível não encontrada.");
        }
    }

    private Aluno validarVersao(UUID id, Long versao) {
        Aluno aluno = consultar(id);
        if (versao == null) {
            throw new ErroApi(HttpStatus.BAD_REQUEST, "VERSAO_OBRIGATORIA", "Informe a versão do cadastro.");
        }
        if (!aluno.getVersao().equals(versao)) {
            throw ErroApi.versaoDesatualizada();
        }
        return aluno;
    }
}
