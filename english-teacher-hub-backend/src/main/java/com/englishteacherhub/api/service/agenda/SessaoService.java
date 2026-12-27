package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.*;
import com.englishteacherhub.api.infra.erro.ErroApi;
import java.time.*;
import java.util.*;
import static org.springframework.http.HttpStatus.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.englishteacherhub.api.service.agenda.Calendario.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class SessaoService {
    private final AgendaRepository banco;
    private final ControleAgenda controle;
    private final GradeService grades;
    private final HistoricoRepository historicos;

    static Sessao projetar(Recorrencia regra, LocalDate data) {
        return new Sessao(null, regra.getAlunoId(), data, regra.getInicio(), regra.getFim(),
                Estado.AGENDADA, regra.getId(), null, null);
    }

    static List<Sessao> ocupantes(LocalDate data, List<Recorrencia> regras, List<Sessao> sessoes) {
        var raizes = new HashSet<UUID>();
        var aulas = new ArrayList<Sessao>();
        for (var aula : sessoes) {
            if (!aula.getData().equals(data)) continue;
            raizes.add(aula.getRecorrenciaId());
            if (aula.ocupa()) aulas.add(aula);
        }
        for (var regra : regras)
            if (regra.ocorre(data) && !raizes.contains(regra.getId())) aulas.add(projetar(regra, data));
        return aulas;
    }

    public Semana semana(LocalDate inicio) {
        exigir(inicio.getDayOfWeek() == DayOfWeek.SUNDAY, "Selecione um domingo.");
        long revisao = banco.revisao();
        // A base da v2 inicia na quarta-feira da semana de transição.
        var grade = grades.vigente(inicio.plusDays(6));
        var fim = inicio.plusWeeks(1);
        var regras = banco.vigentes(null, inicio, fim);
        var sessoes = banco.sessoes(inicio, fim);
        var ids = new HashSet<UUID>();
        regras.stream().filter(r -> primeira(r, inicio, fim) != null).forEach(r -> ids.add(r.getAlunoId()));
        sessoes.forEach(s -> ids.add(s.getAlunoId()));
        var alunos = banco.alunos(ids);
        var origens = historicos.origensResumidas(sessoes);
        var planejadas = banco.planejadas(sessoes);
        var instante = agora();
        var dias = new ArrayList<Dia>();
        for (var data = inicio; data.isBefore(fim); data = data.plusDays(1)) {
            var blocos = new ArrayList<Bloco>();
            dias.add(new Dia(data, blocos));
            if (grade == null || data.isBefore(grade.vigenteDesde())) continue;
            var aulas = new HashMap<LocalTime, Sessao>();
            for (var aula : ocupantes(data, regras, sessoes)) aulas.put(aula.getInicio(), aula);
            for (var hora = grade.inicio(); hora.isBefore(grade.fim());) {
                var aula = aulas.get(hora);
                var limite = aula == null ? hora.plusMinutes(30) : aula.getFim();
                blocos.add(aula == null ? new Bloco(hora, limite, tipo(grade, data, hora).name(), null)
                        : new Bloco(hora, limite, "AULA", montar(aula, alunos.get(aula.getAlunoId()), null,
                                null, null, aula.getId() != null && planejadas.contains(aula.getId()), origens, instante)));
                hora = limite;
            }
        }
        return new Semana(revisao, instante.toLocalDate(), inicio, fim, grade, dias);
    }

    private Aula resumo(Sessao aula, UUID destino) {
        var id = aula.getId();
        return montar(aula, controle.buscar(Aluno.class, aula.getAlunoId()), destino,
                id == null ? null : banco.obter(Planejamento.class, id),
                id == null ? null : banco.obter(Registro.class, id), false, historicos.origens(List.of(aula)), agora());
    }

    static Aula montar(Sessao aula, Aluno aluno, UUID destino, Planejamento plano, Registro registro,
            boolean planejada, Map<UUID, List<Origem>> mapa, LocalDateTime instante) {
        var origens = mapa.getOrDefault(aula.getRemarcadaDeId(), List.of());
        boolean pendente = aula.getStatus() == Estado.AGENDADA && !aula.getData().atTime(aula.getInicio()).isAfter(instante);
        return new Aula(aula.ref(), aula.getId(), aluno.getId(), aluno.getNome(), aluno.getCor(),
                aula.getData(), aula.getInicio(), aula.getFim(), aula.getStatus(),
                aula.getRecorrenciaId(), aula.getRemarcadaDeId(), destino,
                plano == null ? null : plano.dados(), registro == null ? null : registro.dados(),
                planejada || plano != null, pendente, origens.size(), origens, aula.getMotivo());
    }

    private Sessao resolver(String ref) {
        var partes = ref.split("_", -1);
        try {
            if (partes.length == 2 && partes[0].equals("s")) {
                var aula = controle.buscar(Sessao.class, UUID.fromString(partes[1]));
                if (aula.ref().equals(ref)) return aula;
            }
            if (partes.length == 3 && partes[0].equals("r")) {
                var id = UUID.fromString(partes[1]);
                var data = LocalDate.parse(partes[2]);
                if (!id.toString().equals(partes[1])) throw ControleAgenda.ausente();
                var raiz = banco.raiz(id, data);
                if (raiz != null) return raiz;
                var regra = controle.buscar(Recorrencia.class, id);
                if (regra.ocorre(data)) return projetar(regra, data);
            }
        } catch (IllegalArgumentException | DateTimeException e) {
            throw new ErroApi(BAD_REQUEST, "FORMATO_INVALIDO", "Referência inválida.");
        }
        throw ControleAgenda.ausente();
    }

    public Detalhe consultar(String ref) {
        long revisao = banco.revisao();
        var aula = resolver(ref);
        return new Detalhe(revisao, resumo(aula, aula.getStatus() == Estado.REMARCADA
                ? banco.destino(aula.getId()) : null));
    }

    private Sessao agendada(String ref) {
        var aula = resolver(ref);
        if (aula.getStatus() != Estado.AGENDADA)
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "A aula não está mais agendada.");
        return aula;
    }

    private void validarDestino(LocalDate data, LocalTime inicio, LocalTime fim, boolean permitir, Sessao origem) {
        horario(inicio, fim);
        if (origem != null) {
            exigir(!data.isBefore(hoje()), "Remarque para hoje ou depois.");
            exigir(!data.equals(origem.getData()) || !inicio.equals(origem.getInicio()) || !fim.equals(origem.getFim()),
                    "Escolha um destino diferente da origem.");
        }
        var aulas = ocupantes(data, banco.vigentes(null, data, data.plusDays(1)), banco.sessoes(data, data.plusDays(1)));
        for (var aula : aulas)
            if ((origem == null || !aula.ref().equals(origem.ref()))
                    && cruza(inicio, fim, aula.getInicio(), aula.getFim()))
                throw colisao(data, aula.getInicio(), aula.getFim());
        disponibilidade(grades.vigente(data), data, inicio, fim, permitir);
    }

    @Transactional
    public Detalhe criar(Avulsa dados) {
        var agenda = controle.travar();
        controle.ativo(dados.alunoId());
        long revisao = controle.avancar(agenda, dados.revisao());
        validarDestino(dados.data(), dados.inicio(), dados.fim(), dados.permitirForaDaGrade(), null);
        var aula = new Sessao(null, dados.alunoId(), dados.data(), dados.inicio(), dados.fim(),
                Estado.AGENDADA, null, null, null);
        banco.inserir(aula);
        return new Detalhe(revisao, resumo(aula, null));
    }

    @Transactional
    public Detalhe cancelar(String ref, Cancelamento dados) {
        var agenda = controle.travar();
        var aula = agendada(ref);
        long revisao = controle.avancar(agenda, dados.revisao());
        aula.cancelar(opcional(dados.motivo()));
        if (aula.getId() == null) banco.inserir(aula);
        return new Detalhe(revisao, resumo(aula, null));
    }

    @Transactional
    public Remarcacao remarcar(String ref, Destino dados) {
        var agenda = controle.travar();
        var origem = agendada(ref);
        long revisao = controle.avancar(agenda, dados.revisao());
        controle.ativo(origem.getAlunoId());
        validarDestino(dados.data(), dados.inicio(), dados.fim(), dados.permitirForaDaGrade(), origem);
        origem.remarcar(opcional(dados.motivo()));
        if (origem.getId() == null) banco.inserir(origem);
        // Libera o intervalo antes do INSERT, inclusive ao deslocar meia hora no mesmo dia.
        banco.sincronizar();
        var destino = new Sessao(null, origem.getAlunoId(), dados.data(), dados.inicio(), dados.fim(),
                Estado.AGENDADA, null, origem.getId(), null);
        banco.inserir(destino);
        var plano = banco.obter(Planejamento.class, origem.getId());
        if (plano != null) {
            var novo = new Planejamento(destino.getId());
            novo.atualizar(plano.dados());
            banco.inserir(novo);
            banco.remover(plano);
        }
        return new Remarcacao(revisao, resumo(origem, destino.getId()), resumo(destino, null));
    }

    private static String opcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    @Transactional
    public Detalhe planejar(String ref, Preparacao dados) {
        var agenda = controle.travar();
        var aula = agendada(ref);
        long revisao = controle.avancar(agenda, dados.revisao());
        if (aula.getId() == null) banco.inserir(aula);
        var plano = banco.obter(Planejamento.class, aula.getId());
        boolean novo = plano == null;
        if (novo) plano = new Planejamento(aula.getId());
        plano.atualizar(new Plano(dados.tema().strip(), opcional(dados.materiais()), opcional(dados.tarefa())));
        if (novo) banco.inserir(plano);
        return new Detalhe(revisao, resumo(aula, null));
    }

    @Transactional
    public Detalhe registrar(String ref, Conclusao dados) {
        var agenda = controle.travar();
        var aula = resolver(ref);
        long revisao = controle.avancar(agenda, dados.revisao());
        if (!aula.ocupa())
            throw new ErroApi(CONFLICT, "ESTADO_INVALIDO", "Aula cancelada ou remarcada.");
        exigir(!aula.getData().atTime(aula.getInicio()).isAfter(agora()), "A aula ainda não começou.");
        exigir(new HashSet<>(dados.categorias()).size() == dados.categorias().size(), "Não repita categorias.");
        aula.realizar();
        if (aula.getId() == null) banco.inserir(aula);
        var registro = banco.obter(Registro.class, aula.getId());
        boolean novo = registro == null;
        if (novo) registro = new Registro(aula.getId());
        registro.atualizar(new Relato(dados.resumo().strip(), opcional(dados.avancos()),
                opcional(dados.dificuldades()), dados.categorias()));
        if (novo) banco.inserir(registro);
        return new Detalhe(revisao, resumo(aula, null));
    }

    public Livres livres(LocalDate inicio) {
        return exportar(semana(inicio), agora());
    }

    static Livres exportar(Semana semana, LocalDateTime agora) {
        var dias = new ArrayList<DiaLivre>();
        var formato = java.time.format.DateTimeFormatter.ofPattern("dd/MM");
        var nomes = List.of("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo");
        var texto = new StringBuilder("Olá! Estes são meus horários livres de ")
                .append(semana.inicio().format(formato)).append(" a ")
                .append(semana.inicio().plusDays(6).format(formato)).append(" (horário de Brasília).");
        for (var dia : semana.dias()) {
            var vagas = new ArrayList<Vaga>();
            for (var bloco : dia.blocos()) {
                if (!"LIVRE".equals(bloco.tipo()) || !dia.data().atTime(bloco.inicio()).isAfter(agora)) continue;
                var inicio = bloco.inicio();
                if (!vagas.isEmpty() && vagas.getLast().fim().equals(inicio))
                    inicio = vagas.removeLast().inicio();
                vagas.add(new Vaga(inicio, bloco.fim()));
            }
            if (vagas.isEmpty()) continue;
            dias.add(new DiaLivre(dia.data(), vagas));
            texto.append("\n\n").append(nomes.get(dia.data().getDayOfWeek().getValue() - 1))
                    .append(" (").append(dia.data().format(formato)).append(")");
            for (var vaga : vagas)
                texto.append("\n• ").append(vaga.inicio()).append(" às ").append(vaga.fim());
        }
        texto.append("\n\nQual desses horários fica melhor para você?");
        return new Livres(semana.revisao(), semana.inicio(), dias,
                dias.isEmpty() ? "Não há horários livres nesta semana." : texto.toString());
    }
}
