package com.englishteacherhub.api.service.professor;

import com.englishteacherhub.api.domain.professor.*;
import com.englishteacherhub.api.domain.professor.DadosConta.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.infra.security.ContaAtual;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
@Transactional
public class UsuarioService {
    private final ProfessorRepository contas;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<Resumo> listar(Papel papel, Boolean ativo, String busca) {
        return contas.listar(papel, ativo, busca.strip());
    }

    public Identidade criar(Cadastro dados) {
        AuthService.validarSenha(dados.senhaTemporaria());
        var conta = new Professor(dados.nome().strip(), dados.email().toLowerCase(Locale.ROOT),
                encoder.encode(dados.senhaTemporaria()), dados.papel());
        if (dados.papel() == Papel.PROFESSOR)
            conta.assinar(dados.plano(), dados.valorMensal(), dados.proximoVencimento(), dados.observacaoCobranca());
        try {
            contas.saveAndFlush(conta);
        } catch (DataIntegrityViolationException erro) {
            if (erro.getMostSpecificCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()))
                throw new ErroApi(CONFLICT, "EMAIL_EM_USO", "E-mail já cadastrado.");
            throw erro;
        }
        if (conta.getPapel() == Papel.PROFESSOR) criarAgenda(conta.getId());
        return new Identidade(conta);
    }

    // Somente no provisionamento. O identificador é gerado na transação, nunca recebido do cliente.
    private void criarAgenda(UUID id) {
        jdbc.update("insert into agenda (professor_id) values (?)", id);
    }

    private Professor professor(UUID id) {
        var conta = travar(id);
        if (conta.getPapel() != Papel.PROFESSOR)
            throw new ErroApi(NOT_FOUND, "PROFESSOR_NAO_ENCONTRADO", "Professor não encontrado.");
        return conta;
    }

    public void assinatura(UUID id, Assinatura dados) {
        professor(id).assinar(dados.plano(), dados.valorMensal(), dados.proximoVencimento(), dados.observacaoCobranca());
    }

    public void pagar(UUID id, Pagamento dados) {
        var conta = professor(id);
        if (conta.getPlano() == Plano.ISENTO)
            throw new ErroApi(CONFLICT, "ISENTO", "Professor isento de cobrança.");
        conta.registrarPagamento(dados == null ? null : dados.proximoVencimento(), java.time.Instant.now());
    }

    public void desfazerPagamento(UUID id, ReversaoPagamento dados) {
        if (!professor(id).desfazerPagamento(dados.pagamentoId()))
            throw new ErroApi(CONFLICT, "PAGAMENTO_DESATUALIZADO",
                    "O pagamento mudou ou já foi desfeito. Confira a assinatura atual.");
    }

    public void status(UUID id, boolean ativo) {
        var autor = ContaAtual.identidade().id();
        var admins = contas.administradoresAtivos();
        if (admins.stream().noneMatch(a -> autor.equals(a.getId())))
            throw new ErroApi(UNAUTHORIZED, "NAO_AUTORIZADO", "Conta inativa.");
        var conta = travar(id);
        if (!ativo && (id.equals(autor) || conta.isAtivo() && conta.getPapel() == Papel.ADMIN && admins.size() == 1))
            throw new ErroApi(CONFLICT, "ADMIN_PROTEGIDO", "Não é possível desativar esta conta.");
        conta.definirAtivo(ativo);
    }

    public void redefinir(UUID id, Redefinicao dados) {
        AuthService.validarSenha(dados.senhaTemporaria());
        var hash = encoder.encode(dados.senhaTemporaria());
        travar(id).definirSenha(hash, true);
    }

    private Professor travar(UUID id) {
        return contas.travar(id).orElseThrow(() ->
                new ErroApi(NOT_FOUND, "USUARIO_NAO_ENCONTRADO", "Usuário não encontrado."));
    }
}
