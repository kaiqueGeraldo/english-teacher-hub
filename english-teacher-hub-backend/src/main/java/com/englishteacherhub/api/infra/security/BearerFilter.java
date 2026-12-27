package com.englishteacherhub.api.infra.security;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.englishteacherhub.api.domain.professor.ProfessorRepository;
import com.englishteacherhub.api.domain.professor.DadosConta.Identidade;
import com.englishteacherhub.api.infra.erro.Erro;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
class BearerFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final ProfessorRepository contas;
    private final ObjectMapper mapper;

    private void erro(HttpServletResponse response, int status, Erro erro) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getOutputStream().write(mapper.writeValueAsBytes(erro));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            JwtService.Claims claims;
            try {
                claims = jwt.validar(header.substring(7));
            } catch (JWTVerificationException | IllegalArgumentException invalidas) {
                erro(response, 401, Erro.naoAutorizado());
                return;
            }
            var conta = contas.findById(claims.id()).orElse(null);
            if (conta == null || !conta.isAtivo() || conta.getPapel() != claims.papel()) {
                erro(response, 401, Erro.naoAutorizado());
                return;
            }
            String rota = request.getMethod() + " " + request.getRequestURI().substring(request.getContextPath().length());
            if (conta.isPrecisaTrocarSenha() && !List.of("GET /auth/me", "POST /auth/alterar-senha",
                    "POST /auth/logout").contains(rota)) {
                erro(response, 403, new Erro("TROCA_SENHA_OBRIGATORIA", "Altere a senha antes de continuar."));
                return;
            }
            var papel = new SimpleGrantedAuthority("ROLE_" + conta.getPapel());
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(new Identidade(conta), null, List.of(papel)));
        }
        chain.doFilter(request, response);
    }
}
