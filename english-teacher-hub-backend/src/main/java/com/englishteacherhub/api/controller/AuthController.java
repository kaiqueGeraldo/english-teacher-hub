package com.englishteacherhub.api.controller;

import com.englishteacherhub.api.domain.professor.Login;
import com.englishteacherhub.api.service.professor.AuthService;
import com.englishteacherhub.api.domain.professor.DadosConta.*;
import com.englishteacherhub.api.infra.security.ContaAtual;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;

    @PostMapping("/login")
    public AuthService.Sessao login(@RequestBody @Valid Login login) {
        return auth.entrar(login);
    }

    @GetMapping("/me")
    public Identidade identificar() {
        return ContaAtual.identidade();
    }

    @PostMapping("/alterar-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterar(@RequestBody @Valid Troca dados) {
        auth.alterar(dados);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        // O BFF remove o cookie. A API não mantém lista de revogação.
    }
}
