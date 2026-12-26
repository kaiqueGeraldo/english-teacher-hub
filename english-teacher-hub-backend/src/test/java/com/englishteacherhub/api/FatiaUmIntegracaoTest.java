package com.englishteacherhub.api;

import java.util.List;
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
        "hub.professor.email=professor@example.test",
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

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;

    @Test
    @Order(1)
    void inicializaSemReaplicarMigracao() {
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertEquals(1, jdbc.queryForObject("select count(*) from professor where id=1", Integer.class));
        assertEquals(0L, jdbc.queryForObject("select revisao from agenda where id=1", Long.class));
        assertTrue(jdbc.queryForObject("select senha_hash from professor", String.class).startsWith("$2"));
    }

    @Test
    void exigeAutenticacao() throws Exception {
        mvc.perform(get("/alunos")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").exists());
        mvc.perform(get("/auth/user").header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType("application/json").content(LOGIN.replace("valor", "erro")))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIAIS_INVALIDAS"));
        String bearer = login();
        mvc.perform(get("/auth/user").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(1))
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

    private String login() throws Exception {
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
