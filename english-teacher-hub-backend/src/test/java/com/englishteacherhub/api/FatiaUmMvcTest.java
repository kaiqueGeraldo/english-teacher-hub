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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
    @Autowired JwtService jwt;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @MockitoBean ProfessorRepository professores;
    @MockitoBean AlunoRepository alunos;
    @MockitoBean ControleAgenda controle;
    @MockitoBean GradeService grades;
    @MockitoBean RecorrenciaService regras;
    @MockitoBean SessaoService sessoes;
    @MockitoBean PerfilService perfis;

    @Test void validaAcompanhamento() throws Exception {
        String bearer = "Bearer " + jwt.emitir();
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
        String bearer = "Bearer " + jwt.emitir();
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
        mvc.perform(post("/sessoes").header("Authorization", "Bearer " + jwt.emitir())
                .contentType("application/json").content("""
                {"revisao":1,"alunoId":"00000000-0000-4000-a000-000000000014",
                 "data":"2026-12-27","inicio":"11:00","fim":"12:00"}
                """)).andExpect(status().isCreated());
        verify(sessoes).criar(argThat(d -> Boolean.FALSE.equals(d.permitirForaDaGrade())));
    }

    @Test
    void exigeBearerMesmoComCookieEPermiteLogin() throws Exception {
        var professor = mock(Professor.class);
        when(professor.getId()).thenReturn(1L);
        when(professor.getEmail()).thenReturn("professor@example.test");
        when(professor.getSenhaHash()).thenReturn(encoder.encode("teste-apenas"));
        when(professores.findById(1L)).thenReturn(Optional.of(professor));

        mvc.perform(get("/alunos").header("Cookie", "token=" + jwt.emitir()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NAO_AUTORIZADO"));
        String dados = """
                {"email":"professor@example.test","senha":"teste-apenas"}
                """;
        mvc.perform(post("/auth/login").contentType("application/json").content(dados.replace("teste-apenas", "erro")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        var resposta = mvc.perform(post("/auth/login").contentType("application/json").content(dados))
                .andExpect(status().isOk()).andExpect(jsonPath("$.professor.id").value(1))
                .andReturn().getResponse();
        String bearer = "Bearer " + mapper.readTree(resposta.getContentAsByteArray()).get("token").asString();
        mvc.perform(get("/auth/user").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.senhaHash").doesNotExist());
        mvc.perform(post("/auth/logout").header("Authorization", bearer)).andExpect(status().isNoContent());
    }

    @Test
    void validaCorpoPaginacaoEConflitoDeVersao() throws Exception {
        String bearer = "Bearer " + jwt.emitir();
        mvc.perform(get("/alunos?size=101").header("Authorization", bearer)).andExpect(status().isBadRequest());
        mvc.perform(post("/alunos").header("Authorization", bearer).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.nome").value("Campo obrigatório."));
        UUID id = UUID.randomUUID();
        var aluno = mock(Aluno.class);
        when(aluno.getVersao()).thenReturn(1L);
        when(alunos.findById(id)).thenReturn(Optional.of(aluno));
        mvc.perform(put("/alunos/" + id).header("Authorization", bearer).contentType("application/json").content("""
                {"nome":"Teste","nivel":"A1","objetivo":"Teste","whatsapp":"+12025550123",
                "cor":"#abcdef","status":"ATIVO","versao":0}
                """)).andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VERSAO_DESATUALIZADA"));
        verify(aluno, never()).atualizar(any());
    }
}
