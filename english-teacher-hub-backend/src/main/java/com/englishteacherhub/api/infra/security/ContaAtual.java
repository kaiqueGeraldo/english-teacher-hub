package com.englishteacherhub.api.infra.security;

import com.englishteacherhub.api.domain.professor.DadosConta.Identidade;
import com.englishteacherhub.api.domain.professor.Papel;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

public final class ContaAtual {
    private ContaAtual() {}

    public static Identidade identidade() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Identidade conta) return conta;
        throw new AccessDeniedException("Autenticação necessária.");
    }

    public static UUID professorId() {
        var conta = identidade();
        if (conta.papel() != Papel.PROFESSOR || conta.precisaTrocarSenha())
            throw new AccessDeniedException("Agenda indisponível.");
        return conta.id();
    }
}
