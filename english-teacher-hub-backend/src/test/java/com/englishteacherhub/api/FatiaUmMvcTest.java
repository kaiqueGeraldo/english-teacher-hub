package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.service.agenda.*;
import com.englishteacherhub.api.domain.professor.Professor;
import com.englishteacherhub.api.domain.professor.ProfessorRepository;
import com.englishteacherhub.api.infra.security.JwtService;
import com.englishteacherhub.api.infra.security.SecurityConfig;
import com.englishteacherhub.api.service.aluno.AlunoService;
import com.englishteacherhub.api.service.professor.AuthService;
import com.englishteacherhub.api.domain.professor.Papel;
import com.englishteacherhub.api.service.professor.UsuarioService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.webmvc.test.autoconfigure.*;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = "hub.jwt-secret=segredo-ficticio-apenas-para-testes-locais")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({SecurityConfig.class, JwtService.class, AuthService.class, AlunoService.class})
class FatiaUmMvcTest {
    @Autowired MockMvc mvc;
    @MockitoBean com.englishteacherhub.api.documento.DocumentoService documentos;
    @MockitoBean UsuarioService usuarios;
    final UUID docente = UUID.randomUUID();
    final Professor professor = mock(Professor.class);

    @org.junit.jupiter.api.BeforeEach
    void autenticar() {
        when(professor.getId()).thenReturn(docente);
        when(professor.isAtivo()).thenReturn(true);
        when(professor.getPapel()).thenReturn(Papel.PROFESSOR);
        when(professores.findById(docente)).thenReturn(Optional.of(professor));
    }

    @Test void aceitaMultipartSomenteComMetadadosValidos() throws Exception {
        var rota = "/alunos/" + UUID.randomUUID() + "/documentos";
        var token = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(multipart(rota).file("arquivo", "%PDF-".getBytes()).param("titulo", "Teste")
                .param("categoria", "OUTRO").header("Authorization", token)).andExpect(status().isCreated());
        mvc.perform(multipart(rota).param("titulo", "Teste").param("categoria", "OUTRO")
                .header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get(rota + "/" + UUID.randomUUID() + "/download?modo=outro")
                .header("Authorization", token)).andExpect(status().isBadRequest());
    }

    @Test void aplicaPapelTrocaERevogacao() throws Exception {
        String token = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(get("/admin/usuarios").header("Authorization", token)).andExpect(status().isForbidden());
        when(professor.isPrecisaTrocarSenha()).thenReturn(true);
        mvc.perform(get("/alunos").header("Authorization", token)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("TROCA_SENHA_OBRIGATORIA"));
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.precisaTrocarSenha").value(true));
        mvc.perform(post("/auth/logout").header("Authorization", token)).andExpect(status().isNoContent());
        when(professor.isAtivo()).thenReturn(false);
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        verifyNoInteractions(alunos, usuarios);
    }

    @Test void trocaExigeSenhaAtualEDesbloqueiaComMesmoToken() throws Exception {
        var conta = new Professor("Docente", "docente@example.test", encoder.encode("senha-atual"), Papel.PROFESSOR);
        org.springframework.test.util.ReflectionTestUtils.setField(conta, "id", docente);
        when(professores.findById(docente)).thenReturn(Optional.of(conta));
        when(professores.travar(docente)).thenReturn(Optional.of(conta));
        var token = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        for (var nova : java.util.List.of("curta", "senha-atual", "á".repeat(37))) {
            mvc.perform(post("/auth/alterar-senha").header("Authorization", token).contentType("application/json")
                    .content(mapper.writeValueAsBytes(java.util.Map.of("senhaAtual", "senha-atual", "novaSenha", nova))))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/auth/alterar-senha").header("Authorization", token).contentType("application/json")
                .content("""
                        {"senhaAtual":"incorreta","novaSenha":"senha-nova"}
                        """)).andExpect(status().isUnauthorized());
        mvc.perform(get("/dashboard").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(post("/auth/alterar-senha").header("Authorization", token).contentType("application/json")
                .content("""
                        {"senhaAtual":"senha-atual","novaSenha":"senha-nova"}
                        """)).andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertTrue(encoder.matches("senha-nova", conta.getSenhaHash()));
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.precisaTrocarSenha").value(false));
        mvc.perform(get("/dashboard").header("Authorization", token)).andExpect(status().isOk());
    }

    @Test void exigeResponsavelDoMenor() throws Exception {
        mvc.perform(post("/alunos").header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR))
                .contentType("application/json").content("""
                    {"nome":"Teste","menorDeIdade":true,"email":"aluno@example.test","nivel":"A1",
                     "objetivo":"Teste","cor":"#abcdef","status":"ATIVO"}
                    """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.contatoResponsavel").exists());
    }

    @Test void projetaCobrancaApenasNaListaAdministrativa() throws Exception {
        when(professor.getPapel()).thenReturn(Papel.ADMIN);
        var token = "Bearer " + jwt.emitir(docente, Papel.ADMIN);
        var resumo = new com.englishteacherhub.api.domain.professor.DadosConta.Resumo(
                docente, "Teste", "teste@example.test", Papel.PROFESSOR, true, false, java.time.Instant.now(), 0,
                com.englishteacherhub.api.domain.professor.Plano.PADRAO, new java.math.BigDecimal("39.90"), null, null, null, null, null);
        when(usuarios.listar(null, null, "")).thenReturn(java.util.List.of(resumo));
        mvc.perform(get("/admin/usuarios").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].situacaoCobranca").value("SEM_VENCIMENTO"))
                .andExpect(jsonPath("$[0].vencimentoSugerido").isString())
                .andExpect(jsonPath("$[0].valorMensal").value(39.9));
        mvc.perform(get("/auth/me").header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorMensal").doesNotExist());
    }

    @Test void cobrancaRestritaAoAdmin() throws Exception {
        var rota = "/admin/usuarios/" + UUID.randomUUID();
        var token = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(post(rota + "/registrar-pagamento").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(patch(rota + "/assinatura").header("Authorization", token)).andExpect(status().isForbidden());
        when(professor.getPapel()).thenReturn(Papel.ADMIN);
        token = "Bearer " + jwt.emitir(docente, Papel.ADMIN);
        mvc.perform(post(rota + "/registrar-pagamento").header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(patch(rota + "/assinatura").header("Authorization", token).contentType("application/json")
                .content("{\"plano\":\"FUNDADOR\",\"valorMensal\":29.90}")).andExpect(status().isNoContent());
        verify(usuarios).pagar(any(), isNull());
        verify(usuarios).assinatura(any(), any());
    }

    @Test void administradorSemAgenda() throws Exception {
        when(professor.getPapel()).thenReturn(Papel.ADMIN);
        var token = "Bearer " + jwt.emitir(docente, Papel.ADMIN);
        for (var rota : java.util.List.of("/alunos", "/agenda/semana", "/grades", "/recorrencias", "/sessoes/x", "/dashboard"))
            mvc.perform(get(rota).header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/usuarios").header("Authorization", token)).andExpect(status().isOk());
        verifyNoInteractions(alunos, grades, regras, sessoes, dashboard);
    }
    @MockitoBean ApplicationAvailability disponibilidade;

    @Test void healthPublicoDependeDaProntidao() throws Exception {
        when(disponibilidade.getReadinessState()).thenReturn(
                ReadinessState.REFUSING_TRAFFIC, ReadinessState.ACCEPTING_TRAFFIC);
        mvc.perform(get("/health")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(content().string(""));
        mvc.perform(post("/health")).andExpect(status().isUnauthorized());
    }

    @Autowired JwtService jwt;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @MockitoBean ProfessorRepository professores;
    @MockitoBean AlunoRepository alunos;
    @MockitoBean EvolucaoNivelRepository evolucoes;
    @MockitoBean ControleAgenda controle;
    @MockitoBean GradeService grades;
    @MockitoBean RecorrenciaService regras;
    @MockitoBean SessaoService sessoes;
    @MockitoBean PerfilService perfis;
    @MockitoBean DashboardService dashboard;

    @Test void encaminhaFiltroDoHistoricoERecusaEstadoInvalido() throws Exception {
        var id = UUID.randomUUID();
        var rota = "/alunos/" + id + "/historico";
        var bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(get(rota).header("Authorization", bearer).param("status", "CANCELADA"))
                .andExpect(status().isOk());
        verify(perfis).historico(id, 0, 20, com.englishteacherhub.api.domain.agenda.Estado.CANCELADA);
        mvc.perform(get(rota).header("Authorization", bearer).param("status", "INVALIDO"))
                .andExpect(status().isBadRequest());
    }

    @Test void validaMotivoNasDuasOperacoes() throws Exception {
        for (var acao : java.util.List.of("cancelamento", "remarcacao")) {
            for (var tamanho : new int[]{-1, 0, 300, 301}) {
                var corpo = mapper.createObjectNode().put("revisao", 1);
                if (acao.equals("remarcacao"))
                    corpo.put("data", "2027-01-04").put("inicio", "08:00").put("fim", "09:00");
                if (tamanho >= 0) corpo.put("motivo", "m".repeat(tamanho));
                var resposta = mvc.perform(post("/sessoes/ref/" + acao)
                        .header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR))
                        .contentType("application/json").content(corpo.toString()));
                if (tamanho > 300) resposta.andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.motivo").exists());
                else resposta.andExpect(status().isOk());
            }
        }
    }

    @Test void exigeConfirmacaoBooleanaERevisaoInteira() throws Exception {
        var corpo = """
                {"revisao":1,"alunoId":"00000000-0000-4000-a000-000000000014",
                 "data":"2027-01-03","inicio":"11:00","fim":"12:00","permitirForaDaGrade":true}
                """;
        for (var invalido : java.util.List.of(corpo.replace("true", "1"), corpo.replace("true", "\"true\""),
                corpo.replace(":1,", ":1.5,"), corpo.replace("11:00", "24:00"))) {
            mvc.perform(post("/sessoes").header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR))
                    .contentType("application/json").content(invalido))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("FORMATO_INVALIDO"));
        }
        mvc.perform(put("/alunos/" + UUID.randomUUID()).header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR))
                .contentType("application/json").content("""
                    {"nome":"Teste","whatsapp":"+12025550123","nivel":"A1","objetivo":"Prática",
                     "cor":"#abcdef","status":"PAUSADO","versao":0,"encerrarVinculosFuturos":1,"revisao":3}
                    """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("FORMATO_INVALIDO"));
        verifyNoInteractions(sessoes, controle, alunos);
    }

    @Test void falhaDePersistenciaNaoExibeDetalhes() throws Exception {
        when(dashboard.consultar()).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("SQL interno"));
        mvc.perform(get("/dashboard").header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR)))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"codigo":"ERRO_INTERNO","mensagem":"Não foi possível concluir a operação."}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test void limitaPaginacaoAntesDeConsultar() throws Exception {
        var bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        for (String rota : java.util.List.of("/alunos", "/alunos/" + UUID.randomUUID() + "/historico"))
            for (String query : java.util.List.of("size=100000", "size=-1", "size=0", "page=-1"))
                mvc.perform(get(rota + "?" + query).header("Authorization", bearer))
                        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("FORMATO_INVALIDO"));
        verifyNoInteractions(alunos, perfis);
    }

    @Test void validaLimiteEExclusaoDeEvolucao() throws Exception {
        var aluno = UUID.randomUUID();
        var id = UUID.randomUUID();
        var bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        var rota = "/alunos/" + aluno + "/evolucoes-nivel/" + id;
        mvc.perform(put("/alunos/" + aluno).header("Authorization", bearer).contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("observacaoNivel", "x".repeat(501)))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.observacaoNivel").exists());
        mvc.perform(delete(rota)).andExpect(status().isUnauthorized());
        when(evolucoes.excluir(docente, aluno, id)).thenReturn(1, 0);
        mvc.perform(delete(rota).header("Authorization", bearer)).andExpect(status().isNoContent());
        mvc.perform(delete(rota).header("Authorization", bearer)).andExpect(status().isNotFound());
    }

    @Test void inicioEPreviaExigemAutenticacao() throws Exception {
        var id = UUID.randomUUID();
        var rota = "/alunos/" + id + "/impacto-inativacao";
        var bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(get("/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get(rota)).andExpect(status().isUnauthorized());
        var vazio = java.util.List.<Aula>of();
        when(dashboard.consultar()).thenReturn(new DashboardService.Dashboard(java.time.LocalDate.of(2027, 1, 3), 7, true,
                new DashboardService.Resumo(0, 0, 0, 0, 0, 2, 0, 0), vazio, vazio, vazio, java.util.List.of(), vazio));
        mvc.perform(get("/dashboard").header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.disponibilidadeConfigurada").value(true))
                .andExpect(jsonPath("$.resumoSemana.alunosAtivos").value(2)).andExpect(jsonPath("$.aulasHoje").isArray())
                .andExpect(jsonPath("$.resumoSemana.minutosSemanais").value(0))
                .andExpect(jsonPath("$.resumoSemana.semPlanoProximos7Dias").value(0))
                .andExpect(jsonPath("$.distribuicaoSemana").isArray()).andExpect(jsonPath("$.proximasAulas").isArray());
        when(alunos.consultar(id)).thenReturn(Optional.of(mock(Aluno.class)));
        when(controle.impacto(id)).thenReturn(new ControleAgenda.Impacto(7, 2, 3, 1));
        mvc.perform(get(rota).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.revisao").value(7)).andExpect(jsonPath("$.recorrencias").value(2))
                .andExpect(jsonPath("$.aulasFuturas").value(3)).andExpect(jsonPath("$.comPlanejamento").value(1));
    }

    @Test void validaAcompanhamento() throws Exception {
        String bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(put("/sessoes/ref/planejamento").header("Authorization", bearer)
                .contentType("application/json").content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.tema").exists()).andExpect(jsonPath("$.campos.revisao").exists());
        mvc.perform(put("/sessoes/ref/registro").header("Authorization", bearer)
                .contentType("application/json").content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.resumo").exists()).andExpect(jsonPath("$.campos.revisao").exists());
        mvc.perform(put("/sessoes/ref/registro").header("Authorization", bearer)
                .contentType("application/json").content("""
                {"revisao":1,"resumo":"Teste","categorias":["Outra"]}
                """)).andExpect(status().isBadRequest());
        mvc.perform(get("/alunos/" + UUID.randomUUID() + "/historico?size=101").header("Authorization", bearer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validaRevisaoEFormatoDeHorario() throws Exception {
        String bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(get("/agenda/semana?inicio=2026-12-27")).andExpect(status().isUnauthorized());
        mvc.perform(post("/sessoes").header("Authorization", bearer).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.revisao").exists());
        var domingo = java.time.LocalDate.parse("2026-12-27");
        var hora = java.time.LocalTime.of(7, 0);
        var grade = new GradeSemanal(
                UUID.randomUUID(), domingo, hora, hora.plusHours(1), java.util.List.of());
        when(grades.salvar(isNull(), any())).thenReturn(
                new GradeSalva(1, grade));
        mvc.perform(post("/grades").header("Authorization", bearer).contentType("application/json").content("""
                {"revisao":0,"vigenteDesde":"2026-12-27","inicio":"07:00","fim":"08:00","faixas":[]}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.grade.inicio").value("07:00"))
                .andExpect(jsonPath("$.revisao").value(1));
    }

    @Test
    void avulsaSemConfirmacaoNaoRecebePermissaoImplicita() throws Exception {
        mvc.perform(post("/sessoes").header("Authorization", "Bearer " + jwt.emitir(docente, Papel.PROFESSOR))
                .contentType("application/json").content("""
                {"revisao":1,"alunoId":"00000000-0000-4000-a000-000000000014",
                 "data":"2026-12-27","inicio":"11:00","fim":"12:00"}
                """)).andExpect(status().isCreated());
        verify(sessoes).criar(argThat(d -> Boolean.FALSE.equals(d.permitirForaDaGrade())));
    }

    @Test
    void excluirGradeExigeRevisao() throws Exception {
        var id = UUID.randomUUID();
        var bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(delete("/grades/" + id).header("Authorization", bearer)).andExpect(status().isBadRequest());
        mvc.perform(delete("/grades/" + id + "?revisao=7").header("Authorization", bearer))
                .andExpect(status().isNoContent());
        verify(grades).excluir(id, 7L);
    }

    @Test
    void exigeBearerMesmoComCookieEPermiteLogin() throws Exception {
        when(professor.getEmail()).thenReturn("professor@example.test");
        when(professor.getSenhaHash()).thenReturn(encoder.encode("teste-apenas"));
        when(professores.porEmail("professor@example.test")).thenReturn(Optional.of(professor));

        mvc.perform(get("/alunos").header("Cookie", "token=" + jwt.emitir(docente, Papel.PROFESSOR)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NAO_AUTORIZADO"));
        String dados = """
                {"email":"professor@example.test","senha":"teste-apenas"}
                """;
        mvc.perform(post("/auth/login").contentType("application/json").content(dados.replace("teste-apenas", "erro")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        var resposta = mvc.perform(post("/auth/login").contentType("application/json").content(dados))
                .andExpect(status().isOk()).andExpect(jsonPath("$.professor.id").value(docente.toString()))
                .andReturn().getResponse();
        String bearer = "Bearer " + mapper.readTree(resposta.getContentAsByteArray()).get("token").asString();
        mvc.perform(get("/auth/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.senhaHash").doesNotExist());
        mvc.perform(post("/auth/logout").header("Authorization", bearer)).andExpect(status().isNoContent());
    }

    @Test
    void validaCorpoPaginacaoEConflitoDeVersao() throws Exception {
        String bearer = "Bearer " + jwt.emitir(docente, Papel.PROFESSOR);
        mvc.perform(get("/alunos?size=101").header("Authorization", bearer)).andExpect(status().isBadRequest());
        mvc.perform(post("/alunos").header("Authorization", bearer).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.nome").value("Campo obrigatório."));
        UUID id = UUID.randomUUID();
        var aluno = mock(Aluno.class);
        when(aluno.getVersao()).thenReturn(1L);
        when(alunos.consultar(id)).thenReturn(Optional.of(aluno));
        mvc.perform(put("/alunos/" + id).header("Authorization", bearer).contentType("application/json").content("""
                {"nome":"Teste","nivel":"A1","objetivo":"Teste","whatsapp":"+12025550123",
                "cor":"#abcdef","status":"ATIVO","versao":0}
                """)).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VERSAO_DESATUALIZADA"));
        verify(aluno, never()).atualizar(any());
    }
}
