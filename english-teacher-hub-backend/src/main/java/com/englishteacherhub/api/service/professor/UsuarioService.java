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
        jdbc.update("""
                with base as (
                    insert into grade (id, professor_id, vigente_desde, inicio, fim)
                    values (gen_random_uuid(), ?, date '2020-01-01', '07:00', '21:00') returning id
                )
                insert into faixa (id, grade_id, dia_semana, inicio, fim, tipo)
                select gen_random_uuid(), base.id, dia, inicio, fim, tipo
                from base cross join generate_series(1,5) dias(dia)
                cross join (values (time '07:00', time '11:00', 'LIVRE'),
                                   (time '11:00', time '12:30', 'INTERVALO'),
                                   (time '12:30', time '21:00', 'LIVRE')) trechos(inicio, fim, tipo)
                """, id);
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
