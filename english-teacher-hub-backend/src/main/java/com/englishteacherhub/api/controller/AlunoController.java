package com.englishteacherhub.api.controller;

import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.service.aluno.AlunoService;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.agenda.Estado;
import com.englishteacherhub.api.service.agenda.PerfilService;
import com.englishteacherhub.api.service.agenda.ControleAgenda.Impacto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/alunos")
@RequiredArgsConstructor
public class AlunoController {
    private final AlunoService alunos;
    private final PerfilService perfis;

    @GetMapping("/{id}/impacto-inativacao")
    public Impacto impacto(@PathVariable UUID id) { return alunos.impacto(id); }

    @GetMapping("/{id}/perfil")
    public Perfil perfil(@PathVariable UUID id) { return perfis.perfil(id); }

    @GetMapping("/{id}/historico")
    public Historico historico(@PathVariable UUID id, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Estado status) {
        return perfis.historico(id, page, size, status);
    }

    @GetMapping
    public AlunoService.Pagina listar(
            @RequestParam(defaultValue = "") String nome,
            @RequestParam(required = false) StatusAluno status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return alunos.listar(nome, status, page, size);
    }

    @GetMapping("/{id}")
    public Aluno consultar(@PathVariable UUID id) {
        return alunos.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Aluno criar(@RequestBody @Valid DadosAluno dados) {
        return alunos.criar(dados);
    }

    @PutMapping("/{id}")
    public Aluno atualizar(@PathVariable UUID id, @RequestBody @Valid DadosAluno dados) {
        return alunos.atualizar(id, dados);
    }

    @DeleteMapping("/{alunoId}/evolucoes-nivel/{evolucaoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluirEvolucao(@PathVariable UUID alunoId, @PathVariable UUID evolucaoId) {
        alunos.excluirEvolucao(alunoId, evolucaoId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id, @RequestParam @Min(0) long versao) {
        alunos.excluir(id, versao);
    }
}
