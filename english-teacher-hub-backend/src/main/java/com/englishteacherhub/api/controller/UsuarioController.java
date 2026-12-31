package com.englishteacherhub.api.controller;

import com.englishteacherhub.api.domain.professor.DadosConta.*;
import com.englishteacherhub.api.domain.professor.Papel;
import com.englishteacherhub.api.service.professor.UsuarioService;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/usuarios")
@RequiredArgsConstructor
public class UsuarioController {
    private final UsuarioService usuarios;

    @GetMapping
    public List<Resumo> listar(@RequestParam(required = false) Papel papel,
                               @RequestParam(required = false) Boolean ativo,
                               @RequestParam(defaultValue = "") String busca) {
        return usuarios.listar(papel, ativo, busca);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Identidade criar(@Valid @RequestBody Cadastro dados) {
        return usuarios.criar(dados);
    }

    @PatchMapping("/{id}/assinatura")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assinatura(@PathVariable UUID id, @Valid @RequestBody Assinatura dados) {
        usuarios.assinatura(id, dados);
    }

    @PostMapping("/{id}/registrar-pagamento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void pagar(@PathVariable UUID id, @Valid @RequestBody(required = false) Pagamento dados) {
        usuarios.pagar(id, dados);
    }

    @PostMapping("/{id}/desfazer-pagamento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void desfazerPagamento(@PathVariable UUID id, @Valid @RequestBody ReversaoPagamento dados) {
        usuarios.desfazerPagamento(id, dados);
    }

    @PatchMapping("/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void status(@PathVariable UUID id, @Valid @RequestBody Status dados) {
        usuarios.status(id, dados.ativo());
    }

    @PostMapping("/{id}/redefinir-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redefinir(@PathVariable UUID id, @Valid @RequestBody Redefinicao dados) {
        usuarios.redefinir(id, dados);
    }
}
