package com.englishteacherhub.api;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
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
import org.springframework.test.context.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "hub.professor.email=professor@example.test",
        "hub.professor.senha=valor-ficticio-para-testes",
        "hub.jwt-secret=segredo-ficticio-apenas-para-testes-locais"
})
class FatiaDoisIntegracaoTest {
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
        return new DadosAluno(nome, "+12025550123", null, Nivel.A1, "Prática", "#abcdef", status, null, null, versao, null, null, null, null);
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

    @BeforeEach void preparar() {
        jdbc.execute("""
                truncate table registro_categoria, registro, planejamento, sessao, recorrencia,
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
                StatusAluno.PAUSADO, null, null, alunos.consultar(aluno).getVersao(), true, antes.revisao(), null, null);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> alunos.atualizar(aluno, invalido));
        assertEquals(antes, alunos.impacto(aluno));
        assertEquals(StatusAluno.ATIVO, alunos.consultar(aluno).getStatus());
        assertEquals(Estado.AGENDADA, sessoes.consultar(aula.ref()).sessao().status());
    }

    @Test void pausaAtomicaPreservaPlanoEHistorico() {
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
        alunos.atualizar(aluno, pausa(versao, previa.revisao()));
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
                StatusAluno.PAUSADO, null, null, versao, true, revisao, null, null);
    }

    @Test void loteAtomicoComUmaRevisao() {
        var antes = rev();
        var quarta = new HorarioFixo(3, h(19), h(20));
        var sexta = new HorarioFixo(5, h(20), h(21));
        var falha = assertThrows(ErroApi.class, () -> regras.lote(new Lote(antes, aluno, segunda, null,
                List.of(quarta, quarta, new HorarioFixo(5, h(11), h(12))))));
        assertTrue(falha.getMessage().contains("Item 2"));
        assertTrue(falha.getMessage().contains("Item 3"));
        assertEquals(2, falha.getConflitos().size());
        assertEquals(antes, rev());
        assertTrue(regras.listar(aluno).itens().isEmpty());
        var lote = regras.lote(new Lote(antes, aluno, segunda, null, List.of(quarta, sexta)));
        assertEquals(antes + 1, rev());
        assertEquals(2, lote.itens().stream().map(Recorrencia::getId).distinct().count());
        recusar("VERSAO_DESATUALIZADA", () -> regras.lote(new Lote(antes, aluno, segunda, null, List.of(quarta))));
    }

    @Test void adjacenciaColisoesEExclusaoFisica() {
        avulsa(segunda, 8, 10, false);
        avulsa(segunda, 10, 11, false);
        recusar("SOBREPOSICAO", () -> avulsa(segunda, 7, 9, true));
        recusar("SOBREPOSICAO", () -> avulsa(segunda, 8, 10, false));
        var erro = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                jdbc.update("insert into sessao(id,aluno_id,data,inicio,fim,status) values(gen_random_uuid(),?,?,'09:00','10:00','AGENDADA')",
                        aluno, segunda));
        assertEquals("23P01", ((java.sql.SQLException) erro.getMostSpecificCause()).getSQLState());
    }

    @Test void pausaBloqueioERemarcacaoHoje() {
        for (var data : List.of(segunda, segunda.minusDays(1))) {
            recusar("INDISPONIVEL", () -> avulsa(data, 11, 12, false));
            var aula = avulsa(data, 11, 12, true);
            recusar("INDISPONIVEL", () -> sessoes.remarcar(aula.ref(),
                    new Destino(rev(), data.plusWeeks(1), h(11), h(12), false)));
            sessoes.remarcar(aula.ref(), new Destino(rev(), data.plusWeeks(1), h(11), h(12), true));
        }
        recusar("INDISPONIVEL", () -> fixo(1, 11));
        recusar("INDISPONIVEL", () -> fixo(7, 9));
        recusar("INDISPONIVEL", () -> avulsa(segunda, 6, 8, true));
        var aula = avulsa(segunda, 8, 9, false);
        recusar("DADOS_INVALIDOS", () -> sessoes.remarcar(aula.ref(), new Destino(rev(), segunda, h(8), h(9), true)));
        recusar("DADOS_INVALIDOS", () -> sessoes.remarcar(aula.ref(), new Destino(rev(), hoje.minusDays(1), h(7), h(8), true)));
        sessoes.remarcar(aula.ref(), new Destino(rev(), hoje, h(7), h(8), true));
    }

    @Test void concorrencia() throws Exception {
        long revisao = rev();
        var largada = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var respostas = List.of(8, 9).stream().map(hora -> pool.submit(() -> {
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
        recusar("SOBREPOSICAO", () -> sessoes.remarcar(ref, new Destino(rev(), segunda, h(9), h(10), true)));
        assertNull(sessoes.consultar(ref).sessao().id());
        var outroDia = segunda.plusWeeks(1);
        var destino = sessoes.remarcar(ref, new Destino(rev(), outroDia, h(9), h(10), false)).destino();
        assertEquals(2, aulas(outroDia).size());
        assertEquals(destino.id(), sessoes.consultar(ref).sessao().destinoId());
        var nova = sessoes.remarcar(destino.ref(), new Destino(rev(), outroDia, h(9).plusMinutes(30), h(11), false));
        assertEquals(2, nova.destino().remarcacoesCount());
        assertEquals(outroDia, nova.destino().origens().getFirst().data());
        assertEquals(nova.destino().origens(), sessoes.consultar(nova.destino().ref()).sessao().origens());
        assertEquals(nova.destino().origens(), aulas(outroDia).stream()
                .filter(a -> a.ref().equals(nova.destino().ref())).findFirst().orElseThrow().origens());
        sessoes.cancelar(nova.destino().ref(), new Revisao(rev()));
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
        sessoes.cancelar(ref, new Revisao(rev()));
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
        sessoes.cancelar(aula.ref(), new Revisao(rev()));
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
            var mudou = sessoes.remarcar(ref, new Destino(rev(), segunda, h(10), h(11), false));
            assertNull(sessoes.consultar(ref).sessao().planejamento());
            assertEquals(salva.sessao().planejamento(), sessoes.consultar(mudou.destino().ref()).sessao().planejamento());
            recusar("ESTADO_INVALIDO", () -> sessoes.registrar(ref, registro(null)));
            regras.encerrar(regra.getId(), new Corte(rev(), segunda));
            recusar("ALUNO_VINCULADO", () -> alunos.atualizar(aluno, dados("Teste", StatusAluno.INATIVO, 0L)));
            sessoes.cancelar(mudou.destino().ref(), new Revisao(rev()));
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
            var pagina = perfis.historico(aluno, 0, 3);
            assertTrue(pagina.total() == 6 || pagina.total() == 7);
            assertEquals(3, pagina.itens().size());
            assertTrue(pagina.itens().stream().anyMatch(a -> a.ref().equals(ref) && a.registro().equals(corrigida.registro())));
            var ultima = perfis.historico(aluno, (int) pagina.total() - 1, 1).itens().getFirst();
            assertNull(ultima.id());
            assertEquals(data.minusWeeks(5), ultima.data());
            assertTrue(perfis.historico(aluno, 10, 1).itens().isEmpty());
        }

        @Test void terminaisSuprimemProjecoesNoHistorico() {
            jdbc.update("update grade set vigente_desde = ?", domingo.minusWeeks(2));
            var regra = regras.criar(new Fixo(rev(), aluno, 1, domingo.minusWeeks(2), domingo, h(8), h(9))).recorrencia();
            String prefixo = "r_" + regra.getId() + "_";
            sessoes.cancelar(prefixo + domingo.minusDays(13), new Revisao(rev()));
            var destino = sessoes.remarcar(prefixo + domingo.minusDays(6),
                    new Destino(rev(), segunda, h(9), h(10), false)).destino();
            var pagina = perfis.historico(aluno, 0, 20);
            assertEquals(2, pagina.total());
            assertEquals(destino.id(), pagina.itens().getFirst().destinoId());
            assertEquals(Estado.CANCELADA, pagina.itens().getLast().status());
            var perfil = perfis.perfil(aluno);
            assertEquals(destino.id(), perfil.proximaAula().id());
            assertEquals(new Contadores(0, 0, 1), perfil.contadores());
            assertEquals(1, perfil.proximaAula().remarcacoesCount());
        }

        @Test void livresDaMesmaGradeSemNomes() {
            fixo(1, 9);
            avulsa(segunda, 12, 14, false);
            var livres = sessoes.livres(segunda.minusDays(1));
            assertEquals(List.of(new Vaga(h(7), h(9)), new Vaga(h(10), h(11)), new Vaga(h(14), h(21))),
                    livres.dias().getFirst().faixas());
            assertFalse(livres.texto().contains("Teste"));
            grades.salvar(null, new Disponibilidade(rev(), domingo.plusWeeks(3), h(7), h(21),
                    List.of(new Trecho(1, Tipo.LIVRE, h(9), h(10)))));
            assertTrue(sessoes.livres(domingo.plusWeeks(3)).texto().contains("Não há horários"));
            recusar("DADOS_INVALIDOS", () -> sessoes.livres(segunda));
        }
    }
}
