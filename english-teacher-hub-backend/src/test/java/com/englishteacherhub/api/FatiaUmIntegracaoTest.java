package com.englishteacherhub.api;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "hub.professor.email=admin@example.test",
        "hub.professor.senha=valor-ficticio-para-testes",
        "hub.jwt-secret=segredo-ficticio-apenas-para-testes-locais"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FatiaUmIntegracaoTest {
    private static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17-alpine");
    private static final String LOGIN = """
            {"email":"professor@example.test","senha":"valor-ficticio-para-testes"}
            """;
    private static final String ALUNO = """
            {"nome":"Aluno Exemplo","nivel":"B1","objetivo":"Conversação","email":"aluno@example.test",
             "cor":"#123abc","status":"ATIVO","observacoesCombinado":"Teste"}
            """;

    @DynamicPropertySource
    static void configurarBanco(DynamicPropertyRegistry registro) {
        BANCO.start();
        registro.add("spring.datasource.url", BANCO::getJdbcUrl);
        registro.add("spring.datasource.username", BANCO::getUsername);
        registro.add("spring.datasource.password", BANCO::getPassword);
    }

    static final UUID DOCENTE = UUID.randomUUID();

    void prepararProfessor() {
        jdbc.update("""
                insert into professor (id, nome, email, senha_hash, papel)
                select ?, 'Professor', 'professor@example.test', senha_hash, 'PROFESSOR'
                from professor where papel = 'ADMIN' on conflict do nothing
                """, DOCENTE);
        jdbc.update("insert into agenda (professor_id) values (?) on conflict do nothing", DOCENTE);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;

    @Test
    @Order(1)
    void inicializaSemReaplicarMigracao() {
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertEquals(1, jdbc.queryForObject("select count(*) from professor where papel='ADMIN'", Integer.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from agenda", Integer.class));
        prepararProfessor();
        assertEquals(1, jdbc.queryForObject("select count(*) from professor where id=?", Integer.class, DOCENTE));
        assertEquals(0L, jdbc.queryForObject("select revisao from agenda where professor_id=?", Long.class, DOCENTE));
        assertTrue(jdbc.queryForObject("select senha_hash from professor where id=?", String.class, DOCENTE).startsWith("$2"));
    }

    @Test
    void exigeAutenticacao() throws Exception {
        mvc.perform(get("/alunos")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").exists());
        mvc.perform(get("/auth/me").header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType("application/json").content(LOGIN.replace("valor", "erro")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        String bearer = login();
        mvc.perform(get("/auth/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(DOCENTE.toString()))
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
        mvc.perform(post("/auth/logout").header("Authorization", bearer)).andExpect(status().isNoContent());
    }

    @Test
    void cadastraFiltraAtualizaEExcluiComVersao() throws Exception {
        String bearer = login();
        mvc.perform(post("/alunos").header("Authorization", bearer).contentType("application/json")
                        .content(ALUNO.replace("aluno@example.test", "")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.contato").exists());
        mvc.perform(get("/alunos?size=101").header("Authorization", bearer)).andExpect(status().isBadRequest());
        String caminho = criar(bearer, ALUNO);
        mvc.perform(get(caminho).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.observacoesCombinado").value("Teste"));
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json").content(ALUNO))
                .andExpect(status().isBadRequest());
        String atualizacao = ALUNO.replace("ATIVO", "PAUSADO").replace("}", ",\"versao\":0}");
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json").content(atualizacao))
                .andExpect(status().isOk()).andExpect(jsonPath("$.versao").value(1));
        mvc.perform(get("/alunos?nome=eXeMp&status=PAUSADO&size=1&page=0").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.itens[0].status").value("PAUSADO"))
                .andExpect(jsonPath("$.total").value(1));
        for (String consulta : List.of("nome=Exemplo&status=ATIVO", "nome=Inexistente", "page=1&size=1")) {
            mvc.perform(get("/alunos?" + consulta).header("Authorization", bearer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.itens").isEmpty());
        }
        mvc.perform(delete(caminho + "?versao=0").header("Authorization", bearer))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("VERSAO_DESATUALIZADA"));
        mvc.perform(delete(caminho + "?versao=1").header("Authorization", bearer)).andExpect(status().isNoContent());
        mvc.perform(get(caminho).header("Authorization", bearer)).andExpect(status().isNotFound());
    }

    @Test
    void aceitaApenasUmaEdicaoConcorrente() throws Exception {
        String bearer = login();
        String caminho = criar(bearer, ALUNO);
        CountDownLatch largada = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var respostas = List.of("A2", "C2").stream().map(nivel -> executor.submit(() -> {
                assertTrue(largada.await(5, TimeUnit.SECONDS));
                String dados = ALUNO.replace("B1", nivel).replace("}", ",\"versao\":0}");
                return mvc.perform(put(caminho).header("Authorization", bearer)
                        .contentType("application/json").content(dados)).andReturn().getResponse();
            })).toList();
            largada.countDown();
            var a = respostas.getFirst().get(10, TimeUnit.SECONDS);
            var b = respostas.getLast().get(10, TimeUnit.SECONDS);
            assertEquals(List.of(200, 409), List.of(a.getStatus(), b.getStatus()).stream().sorted().toList());
            var conflito = a.getStatus() == 409 ? a : b;
            assertEquals("VERSAO_DESATUALIZADA", mapper.readTree(conflito.getContentAsByteArray()).get("codigo").asString());
        }
        mvc.perform(delete(caminho + "?versao=1").header("Authorization", bearer)).andExpect(status().isNoContent());
    }

    @Test
    void registraOrdenaEExcluiSomenteDoProprioAluno() throws Exception {
        String bearer = login();
        String caminho = criar(bearer, ALUNO);
        String outro = criar(bearer, ALUNO);
        String perfil = caminho + "/perfil";
        var dados = mapper.readTree(ALUNO).deepCopy();
        var corpo = (tools.jackson.databind.node.ObjectNode) dados;
        corpo.put("versao", 0).put("nivel", "B2").put("observacaoNivel", " Marco ");
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json")
                .content(corpo.toString())).andExpect(status().isOk());
        corpo.put("versao", 1).put("nivel", "A1").put("registrarEvolucaoNivel", false);
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json")
                .content(corpo.toString())).andExpect(status().isOk());
        mvc.perform(get(perfil).header("Authorization", bearer))
                .andExpect(jsonPath("$.aluno.nivel").value("A1"))
                .andExpect(jsonPath("$.aluno.versao").value(2))
                .andExpect(jsonPath("$.evolucoesNivel.length()").value(1))
                .andExpect(jsonPath("$.evolucoesNivel[0].nivelNovo").value("B2"));
        corpo.put("versao", 2).put("registrarEvolucaoNivel", true);
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json")
                .content(corpo.toString())).andExpect(status().isOk()).andExpect(jsonPath("$.versao").value(2));
        corpo.put("nivel", "A2").putNull("observacaoNivel");
        mvc.perform(put(caminho).header("Authorization", bearer).contentType("application/json")
                .content(corpo.toString())).andExpect(status().isOk());
        var resposta = mvc.perform(get(perfil).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.evolucoesNivel.length()").value(2))
                .andExpect(jsonPath("$.evolucoesNivel[0].nivelAnterior").value("A1"))
                .andExpect(jsonPath("$.evolucoesNivel[0].nivelNovo").value("A2"))
                .andExpect(jsonPath("$.evolucoesNivel[0].dataMudanca").exists())
                .andExpect(jsonPath("$.evolucoesNivel[1].nivelAnterior").value("B1"))
                .andExpect(jsonPath("$.evolucoesNivel[1].nivelNovo").value("B2"))
                .andExpect(jsonPath("$.evolucoesNivel[1].observacao").value("Marco"))
                .andReturn().getResponse();
        String recurso = "/evolucoes-nivel/" + mapper.readTree(resposta.getContentAsByteArray())
                .get("evolucoesNivel").get(0).get("id").asString();
        mvc.perform(delete(outro + recurso).header("Authorization", bearer)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("EVOLUCAO_NAO_ENCONTRADA"));
        mvc.perform(get(perfil).header("Authorization", bearer))
                .andExpect(jsonPath("$.evolucoesNivel.length()").value(2))
                .andExpect(jsonPath("$.evolucoesNivel[0].nivelNovo").value("A2"));
        mvc.perform(delete(caminho + recurso).header("Authorization", bearer)).andExpect(status().isNoContent());
        mvc.perform(get(perfil).header("Authorization", bearer)).andExpect(jsonPath("$.aluno.nivel").value("A2"))
                .andExpect(jsonPath("$.evolucoesNivel.length()").value(1));
        var alunoId = java.util.UUID.fromString(caminho.substring("/alunos/".length()));
        for (String novo : List.of("A1", "Z9")) {
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> jdbc.update("""
                    insert into evolucao_nivel(id, aluno_id, nivel_anterior, nivel_novo, criado_em)
                    values (gen_random_uuid(), ?, 'A1', ?, now())
                    """, alunoId, novo));
        }
        mvc.perform(delete(caminho + "?versao=3").header("Authorization", bearer)).andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("select count(*) from evolucao_nivel where aluno_id=?", Integer.class, alunoId));
        mvc.perform(delete(outro + "?versao=0").header("Authorization", bearer)).andExpect(status().isNoContent());
    }

    private String login() throws Exception {
        prepararProfessor();
        var resultado = mvc.perform(post("/auth/login").contentType("application/json").content(LOGIN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.professor.email").value("professor@example.test"))
                .andReturn().getResponse();
        return "Bearer " + mapper.readTree(resultado.getContentAsByteArray()).get("token").asString();
    }

    private String criar(String bearer, String dados) throws Exception {
        var resultado = mvc.perform(post("/alunos").header("Authorization", bearer)
                        .contentType("application/json").content(dados))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.versao").value(0))
                .andReturn().getResponse();
        return "/alunos/" + mapper.readTree(resultado.getContentAsByteArray()).get("id").asString();
    }
}
