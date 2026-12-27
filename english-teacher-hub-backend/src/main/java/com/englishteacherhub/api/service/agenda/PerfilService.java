package com.englishteacherhub.api.service.agenda;

import com.englishteacherhub.api.domain.agenda.*;
import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.aluno.Aluno;
import com.englishteacherhub.api.domain.aluno.EvolucaoNivelRepository;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.englishteacherhub.api.service.agenda.Calendario.*;
import static com.englishteacherhub.api.service.agenda.SessaoService.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class PerfilService {
    private final ControleAgenda controle;
    private final AgendaRepository banco;
    private final HistoricoRepository historicos;
    private final EvolucaoNivelRepository evolucoes;

    public Perfil perfil(UUID id) {
        var aluno = controle.buscar(Aluno.class, id);
        var agora = agora();
        var regras = controle.regrasFuturas(id, agora);
        var aula = proxima(agora, regras, banco.futuras(id, agora));
        var plano = aula == null || aula.getId() == null ? null : banco.obter(Planejamento.class, aula.getId());
        var recentes = banco.comDificuldade(id);
        var registros = banco.registros(recentes.stream().map(Sessao::getId).toList());
        var reforcos = recentes.stream().map(s -> {
            var relato = registros.get(s.getId()).dados();
            return new Reforco(s.getData(), relato.dificuldades(), relato.categorias());
        }).toList();
        return new Perfil(aluno, banco.revisao(), aula == null ? null : montar(aula, aluno, null, plano, null,
                false, historicos.origens(List.of(aula)), agora), reforcos, regras, historicos.contadores(id, agora),
                evolucoes.findByAlunoIdOrderByDataMudancaDescCriadoEmDesc(id));
    }

    static Sessao proxima(LocalDateTime agora, List<Recorrencia> regras, List<Sessao> futuras) {
        var raizes = new HashSet<String>();
        var candidatas = new ArrayList<Sessao>();
        for (var aula : futuras) {
            if (aula.getRecorrenciaId() != null) raizes.add(aula.ref());
            if (aula.getStatus() == Estado.AGENDADA) candidatas.add(aula);
        }
        for (var regra : regras) {
            var desde = agora.toLocalDate();
            if (!regra.getInicio().isAfter(agora.toLocalTime())) desde = desde.plusDays(1);
            for (var data = primeira(regra, desde, null); data != null && regra.ocorre(data); data = data.plusWeeks(1)) {
                var aula = projetar(regra, data);
                if (raizes.contains(aula.ref())) continue;
                candidatas.add(aula);
                break;
            }
        }
        return candidatas.stream().min(Comparator.comparing(Sessao::getData).thenComparing(Sessao::getInicio))
                .orElse(null);
    }

    public Historico historico(UUID id, int page, int size) {
        var aluno = controle.buscar(Aluno.class, id);
        var instante = agora();
        var resultado = historicos.listar(id, instante, page, size);
        var origens = historicos.origens(resultado.itens().stream().map(HistoricoRepository.Linha::aula).toList());
        var ids = resultado.itens().stream().map(l -> l.aula().getId()).filter(Objects::nonNull).toList();
        var planos = banco.planos(ids);
        var registros = banco.registros(ids);
        var itens = resultado.itens().stream().map(l -> montar(l.aula(), aluno, l.destino(),
                planos.get(l.aula().getId()), registros.get(l.aula().getId()), false, origens, instante)).toList();
        return new Historico(itens, page, size, resultado.total());
    }
}
