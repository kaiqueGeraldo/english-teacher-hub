package com.englishteacherhub.api.service.professor;

import com.englishteacherhub.api.domain.professor.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.infra.security.JwtService;
import com.englishteacherhub.api.infra.security.ContaAtual;
import com.englishteacherhub.api.domain.professor.DadosConta.*;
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

    public record Sessao(String token, Identidade professor) {
        @Override public String toString() { return "Sessao[oculta]"; }
    }

    public Sessao entrar(Login dados) {
        var conta = professores.porEmail(dados.email()).orElseThrow(this::credenciaisInvalidas);
        if (!conta.isAtivo() || !confere(dados.senha(), conta)) throw credenciaisInvalidas();
        return new Sessao(jwt.emitir(conta.getId(), conta.getPapel()), new Identidade(conta));
    }

    private boolean confere(String senha, Professor conta) {
        return senha.getBytes(StandardCharsets.UTF_8).length <= 72 && encoder.matches(senha, conta.getSenhaHash());
    }

    static void validarSenha(String senha) {
        if (senha.isBlank() || senha.codePointCount(0, senha.length()) < 8 || senha.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ErroApi(HttpStatus.BAD_REQUEST, "SENHA_INVALIDA", "Use pelo menos 8 caracteres e até 72 bytes.");
    }

    @Transactional
    public void alterar(Troca dados) {
        var conta = professores.travar(ContaAtual.identidade().id()).orElseThrow(this::credenciaisInvalidas);
        if (!conta.isAtivo() || !confere(dados.senhaAtual(), conta)) throw credenciaisInvalidas();
        validarSenha(dados.novaSenha());
        if (dados.senhaAtual().equals(dados.novaSenha()))
            throw new ErroApi(HttpStatus.BAD_REQUEST, "SENHA_REPETIDA", "Escolha uma senha diferente.");
        conta.definirSenha(encoder.encode(dados.novaSenha()), false);
    }

    private ErroApi credenciaisInvalidas() {
        return new ErroApi(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "E-mail ou senha inválidos.");
    }
}
