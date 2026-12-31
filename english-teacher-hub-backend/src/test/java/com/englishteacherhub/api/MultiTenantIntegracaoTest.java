package com.englishteacherhub.api;

import java.time.*;
import com.englishteacherhub.api.service.professor.Provisionamento;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "hub.professor.email=admin@example.test",
        "hub.professor.senha=valor-ficticio-para-testes",
        "hub.jwt-secret=segredo-ficticio-apenas-para-testes-locais"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class MultiTenantIntegracaoTest {
    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path arquivos;
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        registro.add("app.storage.provider", () -> "local");
        registro.add("app.storage.local.dir", () -> arquivos.toString());
        BANCO.start();
        registro.add("spring.datasource.url", BANCO::getJdbcUrl);
        registro.add("spring.datasource.username", BANCO::getUsername);
        registro.add("spring.datasource.password", BANCO::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired Provisionamento provisionamento;

    final LocalDate domingo = LocalDate.now(ZoneId.of("America/Sao_Paulo"))
            .with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.SUNDAY));
    final LocalDate segunda = domingo.plusDays(1);
    static String admin;

    JsonNode chamar(String token, AbstractMockHttpServletRequestBuilder<?> request, int esperado, Object... pares) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (pares.length > 0) {
            var corpo = new HashMap<String, Object>();
            for (int i = 0; i < pares.length; i += 2) corpo.put((String) pares[i], pares[i+1]);
            request.contentType("application/json").content(mapper.writeValueAsBytes(corpo));
        }
        var resposta = mvc.perform(request).andExpect(status().is(esperado)).andReturn().getResponse();
        return esperado == 204 ? mapper.nullNode() : mapper.readTree(resposta.getContentAsByteArray());
    }

    String login(String email, String senha) throws Exception {
        var resposta = chamar(null, post("/auth/login"), 200, "email", email, "senha", senha);
        assertFalse(resposta.toString().contains("senhaHash"));
        assertTrue(resposta.get("professor").has("papel"));
        return resposta.get("token").asString();
    }

    // Com instâncias por método, o @TempDir está pronto antes de carregar o contexto Spring.
    @BeforeEach void primeiroAcesso() throws Exception {
        if (admin != null) return;
        admin = login("admin@example.test", "valor-ficticio-para-testes");
        assertTrue(chamar(admin, get("/auth/me"), 200).get("precisaTrocarSenha").asBoolean());
        assertEquals("TROCA_SENHA_OBRIGATORIA", chamar(admin, get("/admin/usuarios"), 403).get("codigo").asString());
        chamar(admin, post("/admin/usuarios"), 403);
        chamar(admin, post("/auth/alterar-senha"), 204, "senhaAtual", "valor-ficticio-para-testes",
                "novaSenha", "nova-senha-de-teste");
    }

    @Test void reinicioPreservaContasExistentes() throws Exception {
        var pendente = novo("pendente@example.test");
        var liberado = professor();
        var consulta = "select id, senha_hash, ativo, papel, precisa_trocar_senha, atualizado_em from professor order by id";
        var antes = jdbc.queryForList(consulta);
        provisionamento.run(null);
        assertTrue(antes.equals(jdbc.queryForList(consulta)));
        chamar(null, post("/auth/login"), 401, "email", "admin@example.test", "senha", "valor-ficticio-para-testes");
        chamar(login("admin@example.test", "nova-senha-de-teste"), get("/admin/usuarios"), 200);
        chamar(pendente, get("/grades"), 403);
        chamar(liberado, get("/grades"), 200);
    }

    @Test void primeiraGradeExigeConfirmacaoEPermaneceIsolada() throws Exception {
        var a = semGrade();
        var b = semGrade();
        assertFalse(chamar(a, get("/dashboard"), 200).get("disponibilidadeConfigurada").asBoolean());
        assertTrue(chamar(a, get("/agenda/semana?inicio=" + domingo), 200).get("grade").isNull());
        assertTrue(chamar(a, get("/agenda/livres?inicio=" + domingo), 200).get("dias").isEmpty());
        avulsa(a, aluno(a), 0, 409);
        configurar(a, 201);
        configurar(a, 409);
        assertTrue(chamar(a, get("/dashboard"), 200).get("disponibilidadeConfigurada").asBoolean());
        var inicial = chamar(a, get("/grades"), 200);
        assertEquals(1, inicial.get("revisao").asInt());
        assertEquals(1, inicial.get("itens").size());
        assertEquals("2019-12-29", inicial.get("itens").get(0).get("vigenteDesde").asString());
        assertTrue(chamar(b, get("/grades"), 200).get("itens").isEmpty());
        chamar(b, post("/grades"), 201, "revisao", 0, "inicio", "08:00", "fim", "18:00",
                "faixas", List.of(Map.of("diaSemana", 1, "inicio", "08:00", "fim", "09:00", "tipo", "LIVRE")));
        assertEquals(inicial, chamar(a, get("/grades"), 200));
    }

    String novo(String email) throws Exception {
        var conta = chamar(admin, post("/admin/usuarios"), 201, "nome", "Docente",
                "email", email, "senhaTemporaria", "senha-inicial");
        assertEquals("PROFESSOR", conta.get("papel").asString());
        assertTrue(conta.get("precisaTrocarSenha").asBoolean());
        return login(email, "senha-inicial");
    }

    void trocar(String token) throws Exception {
        chamar(token, post("/auth/alterar-senha"), 204, "senhaAtual", "senha-inicial", "novaSenha", "senha-definitiva");
    }

    @Test void migraBaseLegadaSemPerderPosseOuRevisao() {
        var config = Flyway.configure().dataSource(BANCO.getJdbcUrl(), BANCO.getUsername(), BANCO.getPassword())
                .schemas("legado").defaultSchema("legado");
        config.target("6").load().migrate();
        jdbc.execute("""
                insert into legado.professor select 1, 'legado@example.test', senha_hash
                    from public.professor where email = 'admin@example.test';
                update legado.agenda set revisao = 37;
                insert into legado.grade values (gen_random_uuid(), '2019-12-29', '07:00', '21:00');
                insert into legado.aluno (id, nome, email, nivel, objetivo, cor, status)
                    values (gen_random_uuid(), 'Exemplo', 'exemplo@example.test', 'A1', 'Teste', '#abcdef', 'ATIVO');
                insert into legado.recorrencia (id, aluno_id, dia_semana, inicio, fim, desde)
                    select gen_random_uuid(), id, 1, '08:00', '09:00', '2020-01-06' from legado.aluno;
                insert into legado.sessao (id, aluno_id, data, inicio, fim, status, recorrencia_id)
                    select gen_random_uuid(), aluno_id, desde, inicio, fim, 'AGENDADA', id from legado.recorrencia;
                """);
        assertEquals(1, config.target("7").load().migrate().migrationsExecuted);
        assertEquals(1, config.target("8").load().migrate().migrationsExecuted);
        assertEquals(1, config.target("9").load().migrate().migrationsExecuted);
        jdbc.update("update legado.professor set ultimo_pagamento_em = now(), proximo_vencimento = '2030-01-31'");
        assertEquals(1, config.target("10").load().migrate().migrationsExecuted);
        assertTrue(jdbc.queryForObject("""
                select pagamento_id is null and ultimo_pagamento_em is not null and proximo_vencimento = '2030-01-31'
                from legado.professor
                """, Boolean.class));
        assertEquals("PADRAO", jdbc.queryForObject("select plano from legado.professor", String.class));
        assertEquals(37L, jdbc.queryForObject("""
                select a.revisao from legado.professor p
                join legado.agenda a on a.professor_id = p.id
                join legado.grade g on g.professor_id = p.id
                join legado.aluno l on l.professor_id = p.id
                join legado.recorrencia r on r.professor_id = p.id and r.aluno_id = l.id
                join legado.sessao s on s.professor_id = p.id and s.recorrencia_id = r.id
                where p.papel = 'PROFESSOR' and p.ativo and not p.precisa_trocar_senha
                    and g.vigente_desde = '2019-12-29'
                """, Long.class));
    }

    @Test void cicloDeConta() throws Exception {
        var id = chamar(admin, get("/auth/me"), 200).get("id").asString();
        assertEquals(0, jdbc.queryForObject("select count(*) from agenda where professor_id = ?", Integer.class, UUID.fromString(id)));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("insert into agenda (professor_id) values (?)", UUID.fromString(id)));
        chamar(admin, get("/agenda/semana?inicio=" + domingo), 403);
        chamar(admin, get("/alunos"), 403);
        chamar(admin, patch("/admin/usuarios/" + id + "/status"), 409, "ativo", false);
        var outro = chamar(admin, post("/admin/usuarios"), 201, "nome", "Gestor", "papel", "ADMIN",
                "email", "gestor@example.test", "senhaTemporaria", "senha-inicial");
        assertEquals("ADMIN", outro.get("papel").asString());
        assertEquals(0, jdbc.queryForObject("select count(*) from agenda where professor_id = ?",
                Integer.class, UUID.fromString(outro.get("id").asString())));
        var gestor = login("gestor@example.test", "senha-inicial");
        trocar(gestor);
        chamar(gestor, get("/admin/usuarios"), 200);
        chamar(gestor, get("/grades"), 403);
        var token = novo("ciclo@example.test");
        var conta = chamar(token, get("/auth/me"), 200);
        var rota = "/admin/usuarios/" + conta.get("id").asString();
        assertEquals("TROCA_SENHA_OBRIGATORIA", chamar(token, get("/alunos"), 403).get("codigo").asString());
        chamar(token, post("/auth/alterar-senha"), 401, "senhaAtual", "incorreta", "novaSenha", "outra-senha");
        chamar(token, post("/auth/alterar-senha"), 400, "senhaAtual", "senha-inicial", "novaSenha", "senha-inicial");
        trocar(token);
        chamar(token, get("/admin/usuarios"), 403);
        var grades = chamar(token, get("/grades"), 200);
        assertEquals(0, grades.get("revisao").asLong());
        assertTrue(grades.get("itens").isEmpty());
        aluno(token);
        var lista = chamar(admin, get("/admin/usuarios?papel=PROFESSOR&ativo=true&busca=CICLO"), 200);
        assertEquals(1, lista.size());
        assertEquals(1, lista.get(0).get("totalAlunos").asLong());
        assertEquals(17, lista.get(0).size());
        assertEquals("PADRAO", lista.get(0).get("plano").asString());
        assertEquals("SEM_VENCIMENTO", lista.get(0).get("situacaoCobranca").asString());
        assertFalse(conta.has("plano"));
        chamar(admin, patch(rota + "/assinatura"), 204, "plano", "FUNDADOR", "valorMensal", 29.90,
                "proximoVencimento", "2020-01-31", "observacaoCobranca", "Manual");
        chamar(token, post(rota + "/registrar-pagamento"), 403);
        chamar(admin, post(rota + "/registrar-pagamento"), 204, "proximoVencimento", "2035-02-28");
        var pago = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        assertEquals("2035-02-28", pago.get("proximoVencimento").asString());
        assertFalse(pago.get("ultimoPagamentoEm").isNull());
        assertEquals("FUNDADOR", pago.get("plano").asString());
        var desfazer = rota + "/desfazer-pagamento";
        var primeiro = pago.get("pagamentoId").asString();
        assertEquals("2020-01-31", pago.get("vencimentoAnterior").asString());
        chamar(token, post(desfazer), 403, "pagamentoId", primeiro);
        chamar(admin, post("/admin/usuarios/" + id + "/desfazer-pagamento"), 404, "pagamentoId", primeiro);
        chamar(admin, post(desfazer), 400, "pagamentoId", null);
        chamar(admin, post(desfazer), 204, "pagamentoId", primeiro);
        chamar(admin, post(desfazer), 409, "pagamentoId", primeiro);
        var restaurado = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        assertTrue(restaurado.get("ultimoPagamentoEm").isNull());
        assertEquals("2020-01-31", restaurado.get("proximoVencimento").asString());
        chamar(admin, post(rota + "/registrar-pagamento"), 204);
        var anterior = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        chamar(gestor, post(rota + "/registrar-pagamento"), 204);
        chamar(admin, post(desfazer), 409, "pagamentoId", anterior.get("pagamentoId").asString());
        var atual = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        chamar(admin, post(desfazer), 204, "pagamentoId", atual.get("pagamentoId").asString());
        var finalizado = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        assertEquals(anterior.get("ultimoPagamentoEm"), finalizado.get("ultimoPagamentoEm"));
        assertEquals(anterior.get("proximoVencimento"), finalizado.get("proximoVencimento"));
        assertTrue(finalizado.get("pagamentoId").isNull());
        chamar(admin, post(rota + "/registrar-pagamento"), 204);
        var ultimo = chamar(admin, get("/admin/usuarios?busca=CICLO"), 200).get(0);
        chamar(gestor, patch(rota + "/assinatura"), 204, "plano", "ISENTO", "valorMensal", 0);
        chamar(admin, post(desfazer), 409, "pagamentoId", ultimo.get("pagamentoId").asString());
        assertFalse(chamar(token, get("/auth/me"), 200).has("valorMensal"));
        assertFalse(lista.toString().contains("senhaHash"));
        chamar(admin, post("/admin/usuarios"), 409, "nome", "Duplicado", "email", "CICLO@example.test",
                "senhaTemporaria", "senha-inicial");
        chamar(admin, post(rota + "/redefinir-senha"), 204, "senhaTemporaria", "nova-temporaria");
        assertEquals("TROCA_SENHA_OBRIGATORIA", chamar(token, get("/dashboard"), 403).get("codigo").asString());
        var novoToken = login("ciclo@example.test", "nova-temporaria");
        chamar(admin, patch(rota + "/status"), 204, "ativo", false);
        chamar(novoToken, get("/auth/me"), 401);
        chamar(token, get("/dashboard"), 401);
        chamar(null, post("/auth/login"), 401, "email", "ciclo@example.test", "senha", "nova-temporaria");
        chamar(admin, patch(rota + "/status"), 204, "ativo", true);
        assertTrue(chamar(novoToken, get("/auth/me"), 200).get("precisaTrocarSenha").asBoolean());
    }

    @Test void documentosPrivadosPreservadosAteExclusaoExplicita() throws Exception {
        String a = semGrade(), b = semGrade();
        String caminho = "/alunos/" + aluno(a), base = caminho + "/documentos";
        byte[] bytes = "%PDF-1.7".getBytes();
        var parte = new org.springframework.mock.web.MockMultipartFile("arquivo", "teste.pdf", "application/pdf", bytes);
        var doc = chamar(a, multipart(base).file(parte).param("titulo", "Teste").param("categoria", "OUTRO"), 201);
        assertFalse(doc.has("storageKey"));
        String item = base + "/" + doc.get("id").asString();
        for (String outro : List.of(b, admin)) {
            int erro = outro.equals(admin) ? 403 : 404;
            chamar(outro, get(base), erro);
            chamar(outro, multipart(base).file(parte).param("titulo", "Teste").param("categoria", "OUTRO"), erro);
            chamar(outro, get(item + "/download"), erro);
            chamar(outro, delete(item), erro);
        }
        chamar(a, get("/alunos/" + aluno(a) + "/documentos/" + doc.get("id").asString() + "/download"), 404);
        assertEquals("DOCUMENTOS_VINCULADOS", chamar(a, delete(caminho + "?versao=0"), 409).get("codigo").asString());
        chamar(a, put(caminho), 200, "nome", "Exemplo", "nivel", "A1", "objetivo", "Teste",
                "email", "aluno@example.test", "cor", "#abcdef", "status", "INATIVO", "versao", 0);
        var lista = chamar(a, get(base), 200);
        assertFalse(lista.toString().contains("storageKey"));
        assertEquals(1, lista.get("totalDocumentos").asInt());
        assertEquals(bytes.length, lista.get("bytesUsadosProfessor").asLong());
        for (boolean inline : List.of(true, false)) {
            var res = mvc.perform(get(item + "/download" + (inline ? "?modo=inline" : ""))
                    .header("Authorization", "Bearer " + a)).andExpect(status().isOk()).andReturn().getResponse();
            assertArrayEquals(bytes, res.getContentAsByteArray());
            assertEquals("application/pdf", res.getContentType());
            assertEquals("nosniff", res.getHeader("X-Content-Type-Options"));
            assertEquals("private, no-store", res.getHeader("Cache-Control"));
            assertTrue(res.getHeader("Content-Disposition").startsWith(inline ? "inline" : "attachment"));
            if (inline) assertEquals("sandbox", res.getHeader("Content-Security-Policy"));
        }
        chamar(a, delete(item), 204);
        chamar(a, get(item + "/download"), 404);
        assertEquals(0, chamar(a, get(base), 200).get("totalDocumentos").asInt());
        try (var caminhos = java.nio.file.Files.walk(arquivos)) {
            assertFalse(caminhos.anyMatch(java.nio.file.Files::isRegularFile));
        }
        chamar(a, delete(caminho + "?versao=1"), 204);
    }

    String aluno(String token) throws Exception {
        return chamar(token, post("/alunos"), 201, "nome", "Exemplo", "nivel", "A1", "objetivo", "Teste",
                "email", "aluno@example.test", "cor", "#abcdef", "status", "ATIVO").get("id").asString();
    }

    void configurar(String token, int esperado) throws Exception {
        chamar(token, post("/grades"), esperado, "revisao", 0, "inicio", "07:00", "fim", "21:00",
                "faixas", List.of(Map.of("diaSemana", 1, "inicio", "07:00", "fim", "11:00", "tipo", "LIVRE")));
    }

    String professor() throws Exception {
        var token = semGrade();
        configurar(token, 201);
        return token;
    }

    String semGrade() throws Exception {
        var token = novo(UUID.randomUUID() + "@example.test");
        trocar(token);
        return token;
    }

    String fixo(String token, String aluno, int esperado) throws Exception {
        var resposta = chamar(token, post("/recorrencias"), esperado, "alunoId", aluno, "revisao", 1,
                "diaSemana", 1, "desde", segunda, "inicio", "08:00", "fim", "09:00");
        return esperado == 201 ? resposta.get("recorrencia").get("id").asString() : null;
    }

    String avulsa(String token, String aluno, int revisao, int esperado) throws Exception {
        var resposta = chamar(token, post("/sessoes"), esperado, "alunoId", aluno, "revisao", revisao,
                "data", segunda, "inicio", "09:00", "fim", "10:00");
        return esperado == 201 ? resposta.get("sessao").get("ref").asString() : null;
    }

    @Test void horariosIguaisEmParalelo() throws Exception {
        var tokens = List.of(professor(), professor());
        var barreira = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var resultados = tokens.stream().map(token -> pool.submit(() -> {
                var aluno = aluno(token);
                barreira.await(10, TimeUnit.SECONDS);
                fixo(token, aluno, 201);
                barreira.await(10, TimeUnit.SECONDS);
                avulsa(token, aluno, 2, 201);
                avulsa(token, aluno, 3, 409);
                var erro = chamar(token, post("/sessoes"), 409, "alunoId", aluno, "revisao", 3,
                        "data", segunda, "inicio", "08:30", "fim", "09:00");
                return erro.get("codigo").asString();
            })).toList();
            for (var resultado : resultados) assertEquals("SOBREPOSICAO", resultado.get(30, TimeUnit.SECONDS));
        }
    }

    @Test void responsavelRestritoAoProfessorSemContatoProprioDoAluno() throws Exception {
        var a = professor();
        var b = professor();
        var menor = chamar(a, post("/alunos"), 201, "nome", "Exemplo", "nivel", "A1", "objetivo", "Teste",
                "menorDeIdade", true, "responsavelNome", "ContatoTeste", "responsavelEmail", "teste@example.test",
                "cor", "#abcdef", "status", "ATIVO");
        var caminho = "/alunos/" + menor.get("id").asString();
        assertEquals("ContatoTeste", chamar(a, get(caminho + "/perfil"), 200).get("aluno").get("responsavelNome").asString());
        chamar(b, get(caminho), 404);
        chamar(b, get(caminho + "/perfil"), 404);
        fixo(a, menor.get("id").asString(), 201);
        var vagas = chamar(a, get("/agenda/livres?inicio=" + segunda.minusDays(1)), 200).toString();
        assertFalse(vagas.contains("ContatoTeste") || vagas.contains("teste@example.test") || vagas.contains("Exemplo"));
    }

    @Test void recursosDeOutroProfessorSaoInvisiveis() throws Exception {
        var a = professor();
        var b = professor();
        var aluno = aluno(a);
        var caminho = "/alunos/" + aluno;
        var grade = "/grades/" + chamar(a, get("/grades"), 200).get("itens").get(0).get("id").asString();
        Object[] dados = {"nome", "Exemplo", "nivel", "A2", "objetivo", "Teste", "email", "aluno@example.test",
                "cor", "#abcdef", "status", "ATIVO", "versao", 0};
        chamar(a, put(caminho), 200, dados);
        var marco = chamar(a, get(caminho + "/perfil"), 200).get("evolucoesNivel").get(0).get("id").asString();
        var regra = fixo(a, aluno, 201);
        var ref = avulsa(a, aluno, 2, 201);
        chamar(a, put("/sessoes/" + ref + "/planejamento"), 200, "revisao", 3, "tema", "Teste");
        var passada = chamar(a, post("/sessoes"), 201, "alunoId", aluno, "revisao", 4,
                "data", segunda.minusWeeks(2), "inicio", "09:00", "fim", "10:00").get("sessao").get("ref").asString();
        chamar(a, put("/sessoes/" + passada + "/registro"), 200, "revisao", 5, "resumo", "Teste");

        for (var sufixo : List.of("", "/perfil", "/historico", "/impacto-inativacao"))
            chamar(b, get(caminho + sufixo), 404);
        chamar(b, put(caminho), 404, dados);
        chamar(b, delete(caminho + "?versao=1"), 404);
        chamar(b, delete(caminho + "/evolucoes-nivel/" + marco), 404);
        chamar(b, put(grade), 404, "revisao", 1, "inicio", "07:00", "fim", "21:00", "faixas", List.of());
        chamar(b, delete(grade + "?revisao=6"), 404);
        chamar(b, get("/recorrencias?alunoId=" + aluno), 404);
        chamar(b, get("/recorrencias?futuras=true&alunoId=" + aluno), 404);
        fixo(b, aluno, 404);
        avulsa(b, aluno, 1, 404);
        chamar(b, post("/recorrencias/" + regra + "/encerramento"), 404, "revisao", 1, "efetivaEm", segunda.plusWeeks(1));
        chamar(b, post("/recorrencias/" + regra + "/alteracoes"), 404, "revisao", 1, "efetivaEm", segunda.plusWeeks(1),
                "diaSemana", 1, "inicio", "10:00", "fim", "11:00");
        for (var referencia : List.of(ref, passada, "r_" + regra + "_" + segunda)) {
            var rota = "/sessoes/" + referencia;
            chamar(b, get(rota), 404);
            chamar(b, post(rota + "/cancelamento"), 404, "revisao", 1);
            chamar(b, post(rota + "/remarcacao"), 404, "revisao", 6, "data", segunda, "inicio", "10:00", "fim", "11:00");
            chamar(b, put(rota + "/planejamento"), 404, "revisao", 1, "tema", "Teste");
            chamar(b, put(rota + "/registro"), 404, "revisao", 1, "resumo", "Teste");
        }
        var idB = UUID.fromString(chamar(b, get("/auth/me"), 200).get("id").asString());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("""
                        insert into sessao (professor_id, id, aluno_id, data, inicio, fim, status)
                        values (?, gen_random_uuid(), ?, ?, '10:00', '11:00', 'AGENDADA')
                        """, idB, UUID.fromString(aluno), segunda));
        var painel = chamar(b, get("/dashboard"), 200);
        assertEquals(0, painel.get("resumoSemana").get("alunosAtivos").asInt());
        assertEquals(0, painel.get("proximasAulas").size());
        assertEquals(0, painel.get("pendenciasRegistro").size());
        assertEquals(0, chamar(b, get("/alunos"), 200).get("total").asInt());
        assertEquals(0, chamar(b, get("/recorrencias"), 200).get("itens").size());
        var livres = chamar(b, get("/agenda/livres?inicio=" + domingo), 200);
        assertEquals(1, livres.get("revisao").asLong());
        var vaga = livres.get("dias").get(0).get("faixas").get(0);
        assertEquals("07:00", vaga.get("inicio").asString());
        assertEquals("11:00", vaga.get("fim").asString());
        assertFalse(livres.toString().contains(aluno));
        assertFalse(chamar(b, get("/agenda/semana?inicio=" + domingo), 200).toString().contains(aluno));
        assertEquals(6, chamar(a, get("/grades"), 200).get("revisao").asLong());
    }
}
