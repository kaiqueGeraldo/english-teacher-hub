package com.englishteacherhub.api.controller;

import com.englishteacherhub.api.domain.professor.Login;
import com.englishteacherhub.api.service.professor.AuthService;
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

    @GetMapping("/user")
    public AuthService.Identidade user() {
        return auth.consultar();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        // O BFF remove o cookie. A v1 não mantém lista de revogação.
    }
}
