package com.englishteacherhub.api.service.professor;

import com.englishteacherhub.api.domain.professor.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.infra.security.JwtService;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {
    private final ProfessorRepository professores;
    private final JwtService jwt;
    private final PasswordEncoder encoder;

    public record Identidade(long id, String email) {}
    public record Sessao(String token, Identidade professor) {}

    public Sessao entrar(Login dados) {
        var professor = buscarProfessor();
        if (dados.senha().getBytes(StandardCharsets.UTF_8).length > 72
                || !encoder.matches(dados.senha(), professor.getSenhaHash())
                || !professor.getEmail().equalsIgnoreCase(dados.email())) {
            throw credenciaisInvalidas();
        }
        return new Sessao(jwt.emitir(), new Identidade(professor.getId(), professor.getEmail()));
    }

    public Identidade consultar() {
        var professor = buscarProfessor();
        return new Identidade(professor.getId(), professor.getEmail());
    }

    private Professor buscarProfessor() {
        return professores.findById(1L).orElseThrow(this::credenciaisInvalidas);
    }

    private ErroApi credenciaisInvalidas() {
        return new ErroApi(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "E-mail ou senha inválidos.");
    }
}
