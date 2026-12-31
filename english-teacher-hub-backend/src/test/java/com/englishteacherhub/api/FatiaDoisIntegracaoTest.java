package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import com.englishteacherhub.api.domain.professor.Papel;
import com.englishteacherhub.api.domain.professor.DadosConta.Identidade;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.*;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

import com.englishteacherhub.api.service.agenda.*;
import com.englishteacherhub.api.service.aluno.AlunoService;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import com.englishteacherhub.api.infra.security.JwtService;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.test.context.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "hub.professor.email=admin@example.test",
        "hub.professor.senha=valor-ficticio-para-testes",
        "hub.jwt-secret=segredo-ficticio-apenas-para-testes-locais"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class FatiaDoisIntegracaoTest {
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
    @Autowired JwtService jwt;
    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BANCO.start();
        registro.add("spring.datasource.url", BANCO::getJdbcUrl);
        registro.add("spring.datasource.username", BANCO::getUsername);
        registro.add("spring.datasource.password", BANCO::getPassword);
    }

    @Autowired GradeService grades;
    @Autowired RecorrenciaService regras;
    @Autowired SessaoService sessoes;
    @Autowired AlunoService alunos;
    @Autowired JdbcTemplate jdbc;
    UUID aluno;
    LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    LocalDate domingo = hoje.minusDays(hoje.getDayOfWeek().getValue() % 7);
    LocalDate segunda = domingo.plusDays(8);

    LocalTime h(int hora) { return LocalTime.of(hora, 0); }
    long rev() { return grades.listar().revisao(); }

    DadosAluno dados(String nome, StatusAluno status, Long versao) {
        return new DadosAluno(nome, "+12025550123", null, Nivel.A1, "Prática", "#abcdef", status, null, null, versao, null, null, null, null, false, null, null, null, null);
    }

    Disponibilidade grade(LocalDate data, int fim) {
        var faixas = new ArrayList<Trecho>();
        for (int dia = 1; dia <= 5; dia++) {
            faixas.add(new Trecho(dia, Tipo.LIVRE, h(7), h(11)));
            faixas.add(new Trecho(dia, Tipo.INTERVALO, h(11), h(12)));
            faixas.add(new Trecho(dia, Tipo.LIVRE, h(12), h(fim)));
        }
        return new Disponibilidade(rev(), data, h(7), h(fim), faixas);
    }

    void autenticar() {
        var conta = new Identidade(DOCENTE, "Professor", "professor@example.test", Papel.PROFESSOR, false);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(conta, null, List.of()));
    }

    @AfterEach void limparContexto() { SecurityContextHolder.clearContext(); }

    ResultActions requisicao(RequestBuilder request) throws Exception {
        limparContexto();
        try {
            return mvc.perform(request);
        } finally {
            autenticar();
        }
    }

    @BeforeEach void preparar() {
        prepararProfessor();
        autenticar();
        jdbc.execute("""
                truncate table aluno_documento, registro_categoria, registro, planejamento, sessao, recorrencia,
                               faixa, grade, evolucao_nivel, aluno
                """);
        aluno = alunos.criar(dados("Teste", StatusAluno.ATIVO, null)).getId();
        grades.salvar(null, grade(domingo, 21));
    }

    Aula avulsa(LocalDate data, int inicio, int fim, boolean permitir) {
        return sessoes.criar(new Avulsa(rev(), aluno, data, h(inicio), h(fim), permitir)).sessao();
    }

    Recorrencia fixo(int dia, int hora) {
        return regras.criar(new Fixo(rev(), aluno, dia, domingo, null, h(hora), h(hora+1))).recorrencia();
    }

    List<Aula> aulas(LocalDate data) {
        var semana = sessoes.semana(data.minusDays(data.getDayOfWeek().getValue() % 7));
        return semana.dias().stream().filter(d -> d.data().equals(data)).flatMap(d -> d.blocos().stream())
                .map(Bloco::sessao).filter(Objects::nonNull).toList();
    }

    void recusar(String codigo, Runnable operacao) {
        long antes = rev();
        assertEquals(codigo, assertThrows(ErroApi.class, operacao::run).getCodigo());
        assertEquals(antes, rev());
    }

    @Autowired DashboardService dashboard;

    @Test void falhaNoFlushDesfazPausaECancelamentos() {
        fixo(1, 8);
        var aula = avulsa(segunda, 10, 11, false);
        var antes = alunos.impacto(aluno);
        // Força falha de persistência depois de modificar as entidades sob a trava.
        var invalido = new DadosAluno("Teste", "+12025550123", null, Nivel.A1, null, "#abcdef",
                StatusAluno.PAUSADO, null, null, alunos.consultar(aluno).getVersao(), true, antes.revisao(), null, null, false, null, null, null, null);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> alunos.atualizar(aluno, invalido));
        assertEquals(antes, alunos.impacto(aluno));
        assertEquals(StatusAluno.ATIVO, alunos.consultar(aluno).getStatus());
        assertEquals(Estado.AGENDADA, sessoes.consultar(aula.ref()).sessao().status());
    }

    @Test void pausaAtomicaPreservaPlanoEHistorico() throws Exception {
        regras.criar(new Fixo(rev(), aluno, 1, segunda, null, h(8), h(9)));
        var ref = aulas(segunda).getFirst().ref();
        sessoes.planejar(ref, new Preparacao(rev(), "Tema", null, null));
        avulsa(segunda, 10, 11, false);
        var passada = avulsa(domingo, 7, 8, true);
        var previa = alunos.impacto(aluno);
        assertEquals(new ControleAgenda.Impacto(rev(), 1, passada.pendente() ? 2 : 3, 1), previa);
        var versao = alunos.consultar(aluno).getVersao();
        recusar("ALUNO_VINCULADO", () -> alunos.atualizar(aluno, dados("Teste", StatusAluno.PAUSADO, versao)));
        recusar("VERSAO_DESATUALIZADA", () -> alunos.atualizar(aluno, pausa(versao, previa.revisao() - 1)));
        assertEquals(previa, alunos.impacto(aluno));
        requisicao(put("/alunos/" + aluno).header("Authorization", "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR))
                .contentType("application/json").content("""
                    {"nome":"Teste","whatsapp":"+12025550123","nivel":"A1","objetivo":"Prática",
                     "cor":"#abcdef","status":"PAUSADO","versao":%d,"encerrarVinculosFuturos":true,"revisao":%d}
                    """.formatted(versao, previa.revisao())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAUSADO"))
                .andExpect(jsonPath("$.versao").value(versao + 1));
        assertEquals(previa.revisao() + 1, rev());
        assertEquals(StatusAluno.PAUSADO, alunos.consultar(aluno).getStatus());
        assertEquals(segunda, regras.listar(aluno).itens().getFirst().getAteExclusivo());
        assertTrue(aulas(segunda).isEmpty());
        assertEquals(Estado.CANCELADA, sessoes.consultar(ref).sessao().status());
        assertNotNull(sessoes.consultar(ref).sessao().planejamento());
        if (passada.pendente()) {
            assertTrue(dashboard.consultar().pendenciasRegistro().stream().anyMatch(a -> a.ref().equals(passada.ref())));
        }
        recusar("ALUNO_VINCULADO", () -> alunos.excluir(aluno, alunos.consultar(aluno).getVersao()));
    }

    private DadosAluno pausa(Long versao, long revisao) {
        return new DadosAluno("Teste", "+12025550123", null, Nivel.A1, "Prática", "#abcdef",
                StatusAluno.PAUSADO, null, null, versao, true, revisao, null, null, false, null, null, null, null);
    }

    @Test void falhaNoSegundoInsertDesfazPrimeiroERevisao() {
        long antes = rev();
        var lote = new Lote(antes, aluno, segunda, null, List.of(
                new HorarioFixo(1, h(8), h(9)), new HorarioFixo(2, h(8), h(9))));
        jdbc.execute("alter table recorrencia add constraint teste_segundo check (dia_semana <> 2)");
        try {
            var erro = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> regras.lote(lote));
            assertTrue(erro.getMostSpecificCause().getMessage().contains("teste_segundo"));
            assertEquals(0, jdbc.queryForObject("select count(*) from recorrencia", Integer.class));
            assertEquals(antes, rev());
        } finally {
            jdbc.execute("alter table recorrencia drop constraint teste_segundo");
        }
    }

    @Test void exclusaoRevalidaBaseEProtegeHistorico() throws Exception {
        var base = sessoes.semana(domingo).grade();
        recusar("ESTADO_INVALIDO", () -> grades.excluir(base.id(), rev()));
        jdbc.update("update grade set vigente_desde = ?", domingo.minusWeeks(1));
        var atual = grades.salvar(null, grade(domingo, 19)).grade();
        var futura = grades.salvar(null, grade(domingo.plusWeeks(1), 21)).grade();
        var aula = avulsa(segunda, 19, 20, false);
        long revisao = rev();
        requisicao(delete("/grades/" + futura.id()).param("revisao", Long.toString(revisao))
                .header("Authorization", "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("INDISPONIVEL"))
                .andExpect(jsonPath("$.conflitos[0].data").value(segunda.toString()))
                .andExpect(jsonPath("$.conflitos[0].inicio").value("19:00"));
        assertEquals(revisao, rev());
        assertEquals(futura.id(), sessoes.semana(domingo.plusWeeks(1)).grade().id());
        sessoes.cancelar(aula.ref(), new Cancelamento(rev(), null));
        var fixa = regras.criar(new Fixo(rev(), aluno, 1, segunda, null, h(20), h(21))).recorrencia();
        recusar("INDISPONIVEL", () -> grades.excluir(futura.id(), rev()));
        assertEquals(fixa.getId(), aulas(segunda).getFirst().recorrenciaId());
        long antes = rev();
        grades.excluir(atual.id(), antes);
        assertEquals(antes + 1, rev());
        assertEquals(base.id(), sessoes.semana(domingo).grade().id());
        assertEquals(h(21), sessoes.semana(domingo.minusWeeks(1)).grade().fim());
        assertEquals(futura.id(), sessoes.semana(domingo.plusWeeks(1)).grade().id());
    }

    @Test void loteAtomicoComUmaRevisao() throws Exception {
        var antes = rev();
        var quarta = new HorarioFixo(3, h(19), h(20));

        var falha = assertThrows(ErroApi.class, () -> regras.lote(new Lote(antes, aluno, segunda, null,
                List.of(quarta, quarta, new HorarioFixo(5, h(11), h(12))))));
        assertTrue(falha.getMessage().contains("Item 2"));
        assertTrue(falha.getMessage().contains("Item 3"));
        assertEquals(2, falha.getConflitos().size());
        assertEquals(antes, rev());
        assertTrue(regras.listar(aluno).itens().isEmpty());
        requisicao(post("/recorrencias/lote").header("Authorization", "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR))
                .contentType("application/json").content("""
                    {"revisao":%d,"alunoId":"%s","desde":"%s","itens":[
                        {"diaSemana":3,"inicio":"19:00","fim":"20:00"},
                        {"diaSemana":5,"inicio":"20:00","fim":"21:00"}]}
                    """.formatted(antes, aluno, segunda)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.revisao").value(antes + 1))
                .andExpect(jsonPath("$.itens[0].id").exists()).andExpect(jsonPath("$.itens[1].id").exists());
        assertEquals(antes + 1, rev());
        var persistidas = regras.listar(aluno).itens();
        assertEquals(List.of(3, 5), persistidas.stream().map(Recorrencia::getDiaSemana).toList());
        assertEquals(2, persistidas.stream().map(Recorrencia::getId).distinct().count());
        recusar("VERSAO_DESATUALIZADA", () -> regras.lote(new Lote(antes, aluno, segunda, null, List.of(quarta))));
    }

    @Test void adjacenciaColisoesEExclusaoFisica() {
        avulsa(segunda, 8, 10, false);
        avulsa(segunda, 10, 11, false);
        recusar("SOBREPOSICAO", () -> avulsa(segunda, 7, 9, true));
        recusar("SOBREPOSICAO", () -> avulsa(segunda, 8, 10, false));
        var erro = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("insert into sessao(professor_id,id,aluno_id,data,inicio,fim,status) values(?,gen_random_uuid(),?,?,'09:00','10:00','AGENDADA')",
                        DOCENTE, aluno, segunda));
        assertEquals("23P01", ((java.sql.SQLException) erro.getMostSpecificCause()).getSQLState());
    }

    @Test void pausaBloqueioERemarcacaoHoje() {
        for (var data : List.of(segunda, segunda.minusDays(1))) {
            recusar("INDISPONIVEL", () -> avulsa(data, 11, 12, false));
            var aula = avulsa(data, 11, 12, true);
            recusar("INDISPONIVEL", () -> sessoes.remarcar(aula.ref(),
                    new Destino(rev(), data.plusWeeks(1), h(11), h(12), false, null)));
            sessoes.remarcar(aula.ref(), new Destino(rev(), data.plusWeeks(1), h(11), h(12), true, null));
        }
        recusar("INDISPONIVEL", () -> fixo(1, 11));
        recusar("INDISPONIVEL", () -> fixo(7, 9));
        recusar("INDISPONIVEL", () -> avulsa(segunda, 6, 8, true));
        var aula = avulsa(segunda, 8, 9, false);
        recusar("DADOS_INVALIDOS", () -> sessoes.remarcar(aula.ref(), new Destino(rev(), segunda, h(8), h(9), true, null)));
        recusar("DADOS_INVALIDOS", () -> sessoes.remarcar(aula.ref(), new Destino(rev(), hoje.minusDays(1), h(7), h(8), true, null)));
        sessoes.remarcar(aula.ref(), new Destino(rev(), hoje, h(7), h(8), true, null));
    }

    @Test void concorrencia() throws Exception {
        long revisao = rev();
        var largada = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var respostas = List.of(8, 9).stream().map(hora -> pool.submit(() -> {
                autenticar();
                assertTrue(largada.await(5, TimeUnit.SECONDS));
                try {
                    sessoes.criar(new Avulsa(revisao, aluno, segunda, h(hora), h(hora+1), false));
                    return "OK";
                } catch (ErroApi e) { return e.getCodigo(); }
            })).toList();
            largada.countDown();
            assertEquals(Set.of("OK", "VERSAO_DESATUALIZADA"), Set.of(
                    respostas.getFirst().get(10, TimeUnit.SECONDS), respostas.getLast().get(10, TimeUnit.SECONDS)));
        }
        assertEquals(revisao + 1, rev());
        assertEquals(1, jdbc.queryForObject("select count(*) from sessao where aluno_id = ?", Integer.class, aluno));
        assertEquals(1, aulas(segunda).size());
    }

    @Test void semHorizonteEComViradaDoAno() {
        avulsa(segunda.plusWeeks(2000), 8, 9, false);
        recusar("SOBREPOSICAO", () -> fixo(1, 8));
        fixo(1, 9);
        recusar("SOBREPOSICAO", () -> avulsa(segunda.plusWeeks(1500), 9, 10, true));
        recusar("SOBREPOSICAO", () -> fixo(1, 9));
        var janeiro = LocalDate.of(hoje.getYear()+1, 1, 1);
        var semana = sessoes.semana(janeiro.minusDays(janeiro.getDayOfWeek().getValue() % 7));
        assertEquals(7, semana.dias().size());
        assertEquals(1, aulas(semana.inicio().plusDays(1)).size());
    }

    @Test void cadeiaDeRemarcacoes() {
        var regra = fixo(1, 8);
        String ref = "r_" + regra.getId() + "_" + segunda;
        avulsa(segunda, 9, 10, false);
        recusar("SOBREPOSICAO", () -> sessoes.remarcar(ref, new Destino(rev(), segunda, h(9), h(10), true, null)));
        assertNull(sessoes.consultar(ref).sessao().id());
        var plano = sessoes.planejar(ref, new Preparacao(rev(), "Tema", "Livro", "Exercício")).sessao().planejamento();
        long antes = rev();
        var outroDia = segunda.plusWeeks(1);
        var destino = sessoes.remarcar(ref, new Destino(rev(), outroDia, h(9), h(10), false, null)).destino();
        assertEquals(2, aulas(outroDia).size());
        assertEquals(destino.id(), sessoes.consultar(ref).sessao().destinoId());
        var nova = sessoes.remarcar(destino.ref(), new Destino(rev(), outroDia, h(9).plusMinutes(30), h(11), false, null));
        assertEquals(antes + 2, rev());
        assertEquals(antes + 2, nova.revisao());
        assertNull(sessoes.consultar(ref).sessao().planejamento());
        assertNull(sessoes.consultar(destino.ref()).sessao().planejamento());
        assertEquals(plano, sessoes.consultar(nova.destino().ref()).sessao().planejamento());
        assertEquals(2, nova.destino().remarcacoesCount());
        assertEquals(outroDia, nova.destino().origens().getFirst().data());
        assertEquals(nova.destino().origens(), sessoes.consultar(nova.destino().ref()).sessao().origens());
        assertEquals(nova.destino().origens(), aulas(outroDia).stream()
                .filter(a -> a.ref().equals(nova.destino().ref())).findFirst().orElseThrow().origens());
        sessoes.cancelar(nova.destino().ref(), new Cancelamento(rev(), null));
        assertEquals(antes + 3, rev());
        assertEquals(Estado.CANCELADA, sessoes.consultar(nova.destino().ref()).sessao().status());
        assertEquals(plano, sessoes.consultar(nova.destino().ref()).sessao().planejamento());
        assertEquals(Estado.REMARCADA, sessoes.consultar(ref).sessao().status());
        assertEquals(Estado.REMARCADA, sessoes.consultar(destino.ref()).sessao().status());
        assertEquals(1, aulas(outroDia).size());
        assertEquals(h(9), aulas(segunda).getFirst().inicio());
        avulsa(segunda, 8, 9, false);
    }

    @Test void mudaSomenteUmFixoPreservandoExcecoes() {
        var regra = fixo(1, 8);
        fixo(5, 20);
        String ref = "r_" + regra.getId() + "_" + segunda;
        sessoes.cancelar(ref, new Cancelamento(rev(), null));
        recusar("EXCECAO_EXISTENTE", () -> regras.alterar(regra.getId(), new Alteracao(rev(), segunda, 1, h(9), h(10))));
        var mudanca = regras.alterar(regra.getId(), new Alteracao(rev(), segunda, 2, h(9), h(10)));
        assertEquals(Estado.CANCELADA, sessoes.consultar(ref).sessao().status());
        assertEquals(h(8), aulas(segunda.minusWeeks(1)).getFirst().inicio());
        assertTrue(aulas(segunda).isEmpty());
        assertEquals(h(9), aulas(segunda.plusDays(1)).getFirst().inicio());
        assertEquals(h(20), aulas(segunda.plusDays(4)).getFirst().inicio());
        regras.encerrar(mudanca.nova().getId(), new Corte(rev(), segunda.plusWeeks(1)));
        assertTrue(aulas(segunda.plusDays(8)).isEmpty());
    }

    @Test void encerraSemFimPreservandoHistoricoEOutrasRegras() {
        var regra = fixo(1, 8);
        assertNull(regra.getAteExclusivo());
        fixo(1, 10);
        var antes = rev();
        regras.encerrar(regra.getId(), new Corte(antes, segunda));
        assertEquals(antes + 1, rev());
        assertEquals(2, aulas(segunda.minusWeeks(1)).size());
        assertEquals(List.of(h(10)), aulas(segunda).stream().map(Aula::inicio).toList());
    }

    @Test void corteAbertoCancelaSomenteRaizSemPlanoDepoisDeValidarTodas() {
        var regra = fixo(1, 8);
        assertNull(regra.getAteExclusivo());
        jdbc.update("""
                insert into sessao (id, professor_id, aluno_id, recorrencia_id, data, inicio, fim, status)
                select gen_random_uuid(), professor_id, aluno_id, id, ?, inicio, fim, 'AGENDADA'
                from recorrencia where id = ?
                """, segunda, regra.getId());
        var ref = "r_" + regra.getId() + "_" + segunda.plusWeeks(1);
        sessoes.planejar(ref, new Preparacao(rev(), "Tema", null, null));
        var antes = rev();
        recusar("PLANO_PENDENTE", () -> regras.encerrar(regra.getId(), new Corte(antes, segunda)));
        assertEquals(antes, rev());
        assertNotNull(sessoes.consultar(ref).sessao().planejamento());
        assertEquals(1, aulas(segunda).size());
        sessoes.cancelar(ref, new Cancelamento(rev(), null));
        regras.encerrar(regra.getId(), new Corte(rev(), segunda));
        assertTrue(aulas(segunda).isEmpty());
        assertEquals(Estado.CANCELADA, sessoes.consultar("r_" + regra.getId() + "_" + segunda).sessao().status());
    }

    @Test void disponibilidadeVersionada() {
        var inicio = segunda.minusDays(1);
        var grade = grades.salvar(null, grade(inicio, 20)).grade();
        assertEquals(h(21), sessoes.semana(domingo).grade().fim());
        assertEquals(h(20), sessoes.semana(inicio).grade().fim());
        recusar("INDISPONIVEL", () -> fixo(1, 20));
        fixo(1, 18);
        recusar("INDISPONIVEL", () -> grades.salvar(grade.id(), grade(inicio, 18)));
        grades.salvar(grade.id(), grade(inicio, 19));
        avulsa(segunda.plusDays(1), 18, 19, false);
        recusar("DADOS_INVALIDOS", () -> grades.salvar(sessoes.semana(domingo).grade().id(), grade(domingo, 21)));
    }

    @Test void vinculosDoAlunoERevisao() {
        var aula = avulsa(segunda, 8, 9, false);
        var antes = rev();
        alunos.atualizar(aluno, dados("Novo", StatusAluno.ATIVO, 0L));
        assertEquals(antes+1, rev());
        assertEquals("Novo", aulas(segunda).getFirst().nome());
        recusar("ALUNO_VINCULADO", () -> alunos.atualizar(aluno, dados("Novo", StatusAluno.PAUSADO, 1L)));
        sessoes.cancelar(aula.ref(), new Cancelamento(rev(), null));
        recusar("ALUNO_VINCULADO", () -> alunos.excluir(aluno, 1));
        alunos.atualizar(aluno, dados("Novo", StatusAluno.PAUSADO, 1L));
        recusar("ESTADO_INVALIDO", () -> fixo(1, 8));
    }

    @Test void regraFuturaBloqueiaInativacaoMesmoSemRaizes() {
        fixo(2, 9);
        recusar("ALUNO_VINCULADO", () -> alunos.atualizar(aluno, dados("Teste", StatusAluno.INATIVO, 0L)));
        recusar("ALUNO_VINCULADO", () -> alunos.excluir(aluno, 0L));
    }

    @Test void gradeNaoPodeOcultarAvulsaDistante() {
        avulsa(segunda.plusWeeks(120), 19, 21, false);
        recusar("INDISPONIVEL", () -> grades.salvar(null, grade(segunda.minusDays(1), 20)));
        assertEquals(1, grades.listar().itens().size());
    }

    @Nested
    class FatiaTres {
        @Autowired PerfilService perfis;

        @Test void corteNoDiaSeguinteECancelamentoLiberamHorarioInclusiveParaLote() {
            var inicio = LocalTime.of(7, 30);
            var fim = LocalTime.of(8, 30);
            var antiga = regras.criar(new Fixo(rev(), aluno, 1, segunda, null, inicio, fim)).recorrencia();
            regras.encerrar(antiga.getId(), new Corte(rev(), segunda.plusDays(1)));
            String ref = "r_" + antiga.getId() + "_" + segunda;
            sessoes.cancelar(ref, new Cancelamento(rev(), null));
            assertTrue(perfis.perfil(aluno).recorrencias().isEmpty());
            assertTrue(regras.futuras(null).itens().isEmpty());
            assertTrue(aulas(segunda).isEmpty());
            regras.lote(new Lote(rev(), aluno, segunda, null, List.of(new HorarioFixo(1, inicio, fim))));
            assertEquals(1, aulas(segunda).size());
            assertEquals(1, aulas(segunda.plusWeeks(1)).size());
            assertEquals(Estado.CANCELADA, sessoes.consultar(ref).sessao().status());
            assertEquals(1, perfis.perfil(aluno).recorrencias().size());
        }

        @Test void encerraNaPrimeiraAulaSemReservarADataDeCriacao() {
            var regra = regras.criar(new Fixo(rev(), aluno, 1, segunda, null, h(8), h(9))).recorrencia();
            regras.encerrar(regra.getId(), new Corte(rev(), segunda));
            assertTrue(aulas(segunda).isEmpty());
            assertTrue(regras.futuras(null).itens().isEmpty());
            regras.criar(new Fixo(rev(), aluno, 1, segunda, null, h(8), h(9)));
            assertEquals(1, aulas(segunda).size());
        }

        @Test void registraAvulsaNaSemanaAnteriorComGradeInicial() throws Exception {
            var aula = avulsa(domingo.minusDays(6), 8, 9, false);
            sessoes.registrar(aula.ref(), registro(null));
            assertEquals(Estado.REALIZADA, sessoes.consultar(aula.ref()).sessao().status());
            requisicao(delete("/alunos/" + aluno).param("versao", Long.toString(alunos.consultar(aluno).getVersao()))
                    .header("Authorization", "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("ALUNO_VINCULADO"));
        }

        @Test void rejeitaExcessoSemAlterarRevisaoEAceitaOmissao() throws Exception {
            var aula = avulsa(domingo.minusDays(6), 8, 9, false);
            var rota = "/sessoes/" + aula.ref() + "/cancelamento";
            var bearer = "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR);
            long antes = rev();
            requisicao(post(rota).header("Authorization", bearer).contentType("application/json")
                    .content("""
                            {"revisao":%d,"motivo":"%s"}
                            """.formatted(antes, "x".repeat(301))))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.motivo").exists());
            assertEquals(antes, rev());
            requisicao(post(rota).header("Authorization", bearer).contentType("application/json")
                    .content("""
                            {"revisao":%d}
                            """.formatted(antes))).andExpect(status().isOk());
            assertNull(sessoes.consultar(aula.ref()).sessao().motivo());
        }

        @Test void historicoImediatoDeTerminaisFuturosComFiltroEPaginacao() throws Exception {
            var rota = "/alunos/" + aluno + "/historico";
            var bearer = "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR);
            var origem = avulsa(segunda, 8, 9, false);
            sessoes.planejar(origem.ref(), new Preparacao(rev(), "Tema", null, null));
            var destino = sessoes.remarcar(origem.ref(),
                    new Destino(rev(), segunda, h(9), h(10), false, "Mudança")).destino();
            requisicao(get(rota).header("Authorization", bearer)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.itens[0].status").value("REMARCADA"))
                    .andExpect(jsonPath("$.itens[0].motivo").value("Mudança"))
                    .andExpect(jsonPath("$.itens[0].destinoId").value(destino.id().toString()));

            sessoes.cancelar(destino.ref(), new Cancelamento(rev(), "Viagem"));
            avulsa(segunda, 10, 11, false);
            requisicao(get(rota).header("Authorization", bearer).param("size", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                    .andExpect(jsonPath("$.itens[0].status").value("CANCELADA"))
                    .andExpect(jsonPath("$.itens[0].motivo").value("Viagem"))
                    .andExpect(jsonPath("$.itens[0].planejamento.tema").value("Tema"))
                    .andExpect(jsonPath("$.itens[0].remarcadaDeId").value(origem.id().toString()))
                    .andExpect(jsonPath("$.itens[0].origens[0].motivo").value("Mudança"));
            requisicao(get(rota).header("Authorization", bearer).param("status", "REMARCADA"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.itens[0].ref").value(origem.ref()));
            requisicao(get(rota).header("Authorization", bearer).param("status", "CANCELADA").param("page", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.itens").isEmpty());
            requisicao(get(rota).header("Authorization", bearer).param("status", "AGENDADA"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
            requisicao(get("/alunos/" + aluno + "/perfil").header("Authorization", bearer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.contadores.canceladas").value(1))
                    .andExpect(jsonPath("$.contadores.remarcadas").value(1))
                    .andExpect(jsonPath("$.contadores.pendentes").value(0));
        }

        @Test void preservaMotivoIndividualNoHistoricoENaCadeia() {
            var data = domingo.minusDays(6);
            var raiz = avulsa(data, 8, 9, false);
            var meio = sessoes.remarcar(raiz.ref(), new Destino(rev(), segunda, h(8), h(9), false, "  A  ")).destino();
            var fim = sessoes.remarcar(meio.ref(), new Destino(rev(), segunda, h(9), h(10), false, "B")).destino();
            var detalhe = sessoes.consultar(fim.ref()).sessao();
            assertNull(detalhe.motivo());
            assertEquals(List.of("B", "A"), detalhe.origens().stream().map(Origem::motivo).toList());
            assertTrue(aulas(segunda).getFirst().origens().stream().allMatch(o -> o.motivo() == null));
            var outra = avulsa(data, 9, 10, false);
            sessoes.cancelar(outra.ref(), new Cancelamento(rev(), "x".repeat(300)));
            assertEquals("x".repeat(300), sessoes.consultar(outra.ref()).sessao().motivo());
            assertEquals(List.of("B", "x".repeat(300), "A"),
                    perfis.historico(aluno, 0, 10, null).itens().stream().map(Aula::motivo).toList());
            sessoes.cancelar(fim.ref(), new Cancelamento(rev(), "   "));
            assertNull(sessoes.consultar(fim.ref()).sessao().motivo());
        }

        Conclusao registro(String dificuldade) {
            return new Conclusao(rev(), "Resumo", "Progresso", dificuldade, List.of(Categoria.Speaking));
        }

        @Test void planoProtegidoTransferidoEInativacao() {
            var regra = fixo(1, 8);
            var ref = "r_" + regra.getId() + "_" + segunda;
            var antes = rev();
            var salva = sessoes.planejar(ref, new Preparacao(antes, "Tema", "Livro", null));
            assertEquals(antes + 1, salva.revisao());
            assertNotNull(salva.sessao().id());
            recusar("VERSAO_DESATUALIZADA", () -> sessoes.planejar(ref, new Preparacao(antes, "Outro", null, null)));
            recusar("PLANO_PENDENTE", () -> regras.alterar(regra.getId(), new Alteracao(rev(), segunda, 3, h(9), h(10))));
            recusar("PLANO_PENDENTE", () -> regras.encerrar(regra.getId(), new Corte(rev(), segunda)));
            recusar("DADOS_INVALIDOS", () -> sessoes.registrar(ref, registro(null)));
            var mudou = sessoes.remarcar(ref, new Destino(rev(), segunda, h(10), h(11), false, null));
            assertNull(sessoes.consultar(ref).sessao().planejamento());
            assertEquals(salva.sessao().planejamento(), sessoes.consultar(mudou.destino().ref()).sessao().planejamento());
            recusar("ESTADO_INVALIDO", () -> sessoes.registrar(ref, registro(null)));
            regras.encerrar(regra.getId(), new Corte(rev(), segunda));
            recusar("ALUNO_VINCULADO", () -> alunos.atualizar(aluno, dados("Teste", StatusAluno.INATIVO, 0L)));
            sessoes.cancelar(mudou.destino().ref(), new Cancelamento(rev(), null));
            recusar("ESTADO_INVALIDO", () -> sessoes.registrar(mudou.destino().ref(), registro(null)));
        }

        @Test void corrigeRaizECombinaHistoricoComPendentes() {
            jdbc.update("update grade set vigente_desde = ?", domingo.minusWeeks(6));
            var regra = regras.criar(new Fixo(rev(), aluno, 1, domingo.minusWeeks(6), null, h(8), h(9))).recorrencia();
            String prefixo = "r_" + regra.getId() + "_";
            var data = domingo.minusWeeks(1).plusDays(1);
            for (int i = 1; i <= 4; i++)
                sessoes.registrar(prefixo + data.minusWeeks(i), registro("Item " + i));
            String ref = prefixo + data;
            recusar("DADOS_INVALIDOS", () -> sessoes.registrar(ref, new Conclusao(rev(), "Teste", null, null,
                    List.of(Categoria.Grammar, Categoria.Grammar))));
            var aula = sessoes.registrar(ref, registro("Inicial")).sessao();
            var corrigida = sessoes.registrar(ref, new Conclusao(rev(), "Correção", null, " ",
                    List.of(Categoria.Grammar, Categoria.Listening))).sessao();
            assertEquals(aula.id(), corrigida.id());
            assertEquals(Estado.REALIZADA, corrigida.status());
            assertEquals(2, sessoes.consultar(ref).sessao().registro().categorias().size());
            assertEquals(5, jdbc.queryForObject("select count(*) from sessao", Integer.class));
            recusar("ESTADO_INVALIDO", () -> sessoes.planejar(ref, new Preparacao(rev(), "Tema", null, null)));
            var proxima = perfis.perfil(aluno).proximaAula();
            sessoes.planejar(proxima.ref(), new Preparacao(rev(), "Tema", null, null));
            var perfil = perfis.perfil(aluno);
            assertEquals("Tema", perfil.proximaAula().planejamento().tema());
            assertEquals(List.of("Item 1", "Item 2", "Item 3"),
                    perfil.ultimasDificuldades().stream().map(Reforco::dificuldades).toList());
            assertEquals(List.of(Categoria.Speaking), perfil.ultimasDificuldades().getFirst().categorias());
            var pagina = perfis.historico(aluno, 0, 3, null);
            assertTrue(pagina.total() == 6 || pagina.total() == 7);
            assertEquals(3, pagina.itens().size());
            assertTrue(pagina.itens().stream().anyMatch(a -> a.ref().equals(ref) && a.registro().equals(corrigida.registro())));
            var ultima = perfis.historico(aluno, (int) pagina.total() - 1, 1, null).itens().getFirst();
            assertNull(ultima.id());
            assertEquals(data.minusWeeks(5), ultima.data());
            var fora = perfis.historico(aluno, 10, 1, null);
            assertTrue(fora.itens().isEmpty());
            assertEquals(pagina.total(), fora.total());
        }

        @Test void perfilIgnoraRaizCanceladaEComparaComAvulsa() {
            var regra = regras.criar(new Fixo(rev(), aluno, 1, segunda, null, h(8), h(9))).recorrencia();
            var ref = "r_" + regra.getId() + "_" + segunda;
            sessoes.cancelar(ref, new Cancelamento(rev(), null));
            var avulsa = avulsa(segunda.plusDays(2), 10, 11, false);
            assertEquals(avulsa.id(), perfis.perfil(aluno).proximaAula().id());
            sessoes.cancelar(avulsa.ref(), new Cancelamento(rev(), null));
            assertEquals(segunda.plusWeeks(1), perfis.perfil(aluno).proximaAula().data());
        }

        @Test void terminaisSuprimemProjecoesNoHistorico() {
            jdbc.update("update grade set vigente_desde = ?", domingo.minusWeeks(2));
            var regra = regras.criar(new Fixo(rev(), aluno, 1, domingo.minusWeeks(2), domingo, h(8), h(9))).recorrencia();
            String prefixo = "r_" + regra.getId() + "_";
            sessoes.cancelar(prefixo + domingo.minusDays(13), new Cancelamento(rev(), null));
            var destino = sessoes.remarcar(prefixo + domingo.minusDays(6),
                    new Destino(rev(), segunda, h(9), h(10), false, null)).destino();
            var pagina = perfis.historico(aluno, 0, 20, null);
            assertEquals(2, pagina.total());
            assertEquals(destino.id(), pagina.itens().getFirst().destinoId());
            assertEquals(Estado.CANCELADA, pagina.itens().getLast().status());
            var perfil = perfis.perfil(aluno);
            assertEquals(destino.id(), perfil.proximaAula().id());
            assertEquals(new Contadores(0, 0, 1, 1), perfil.contadores());
            assertEquals(1, perfil.proximaAula().remarcacoesCount());
        }

        @Test void livresDaMesmaGradeSemNomes() throws Exception {
            fixo(1, 9);
            avulsa(segunda, 12, 14, false);
            var livres = sessoes.livres(segunda.minusDays(1));
            assertEquals(List.of(new Vaga(h(7), h(9)), new Vaga(h(10), h(11)), new Vaga(h(14), h(21))),
                    livres.dias().getFirst().faixas());
            assertFalse(livres.texto().contains("Teste"));
            var json = requisicao(get("/agenda/livres").param("inicio", segunda.minusDays(1).toString())
                    .header("Authorization", "Bearer " + jwt.emitir(DOCENTE, Papel.PROFESSOR)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.dias[0].faixas[0].fim").value("09:00"))
                    .andReturn().getResponse().getContentAsString();
            for (var privado : List.of("Teste", aluno.toString(), "+12025550123", "alunoId", "planejamento", "email"))
                assertFalse(json.contains(privado));
            grades.salvar(null, new Disponibilidade(rev(), domingo.plusWeeks(3), h(7), h(21),
                    List.of(new Trecho(1, Tipo.LIVRE, h(9), h(10)))));
            assertTrue(sessoes.livres(domingo.plusWeeks(3)).texto().contains("Não há horários"));
            recusar("DADOS_INVALIDOS", () -> sessoes.livres(segunda));
        }
    }
}
