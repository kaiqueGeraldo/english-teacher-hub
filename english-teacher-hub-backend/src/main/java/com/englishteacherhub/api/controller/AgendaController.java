package com.englishteacherhub.api.controller;

import com.englishteacherhub.api.domain.agenda.DadosAgenda.*;
import com.englishteacherhub.api.domain.agenda.Recorrencia;
import com.englishteacherhub.api.service.agenda.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequiredArgsConstructor
public class AgendaController {
    private final DashboardService dashboard;

    @GetMapping("/dashboard")
    public DashboardService.Dashboard dashboard() { return dashboard.consultar(); }

    private final GradeService grades;
    private final RecorrenciaService regras;
    private final SessaoService sessoes;

    @GetMapping("/agenda/semana")
    public Semana semana(@RequestParam LocalDate inicio) { return sessoes.semana(inicio); }

    @GetMapping("/grades")
    public Lista<GradeSemanal> grades() { return grades.listar(); }

    @PostMapping("/grades")
    @ResponseStatus(CREATED)
    public GradeSalva criar(@Valid @RequestBody Disponibilidade dados) { return grades.salvar(null, dados); }

    @PutMapping("/grades/{id}")
    public GradeSalva editar(@PathVariable UUID id, @Valid @RequestBody Disponibilidade dados) {
        return grades.salvar(id, dados);
    }

    @DeleteMapping("/grades/{id}")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable UUID id, @RequestParam long revisao) {
        grades.excluir(id, revisao);
    }

    @GetMapping("/recorrencias")
    public Lista<Recorrencia> listar(@RequestParam(required = false) UUID alunoId,
            @RequestParam(defaultValue = "false") boolean futuras) {
        return futuras ? regras.futuras(alunoId) : regras.listar(alunoId);
    }

    @PostMapping("/recorrencias/lote")
    @ResponseStatus(CREATED)
    public Lista<Recorrencia> lote(@Valid @RequestBody Lote dados) { return regras.lote(dados); }

    @PostMapping("/recorrencias")
    @ResponseStatus(CREATED)
    public RegraSalva criar(@Valid @RequestBody Fixo dados) { return regras.criar(dados); }

    @PostMapping("/recorrencias/{id}/alteracoes")
    public Mudanca alterar(@PathVariable UUID id, @Valid @RequestBody Alteracao dados) {
        return regras.alterar(id, dados);
    }

    @PostMapping("/recorrencias/{id}/encerramento")
    public RegraSalva encerrar(@PathVariable UUID id, @Valid @RequestBody Corte dados) {
        return regras.encerrar(id, dados);
    }

    @PostMapping("/sessoes")
    @ResponseStatus(CREATED)
    public Detalhe criar(@Valid @RequestBody Avulsa dados) { return sessoes.criar(dados); }

    @GetMapping("/sessoes/{ref}")
    public Detalhe consultar(@PathVariable String ref) { return sessoes.consultar(ref); }

    @PostMapping("/sessoes/{ref}/cancelamento")
    public Detalhe cancelar(@PathVariable String ref, @Valid @RequestBody Cancelamento dados) {
        return sessoes.cancelar(ref, dados);
    }

    @PostMapping("/sessoes/{ref}/remarcacao")
    public Remarcacao remarcar(@PathVariable String ref, @Valid @RequestBody Destino dados) {
        return sessoes.remarcar(ref, dados);
    }

    @GetMapping("/agenda/livres")
    public Livres livres(@RequestParam LocalDate inicio) { return sessoes.livres(inicio); }

    @PutMapping("/sessoes/{ref}/planejamento")
    public Detalhe planejar(@PathVariable String ref, @Valid @RequestBody Preparacao dados) {
        return sessoes.planejar(ref, dados);
    }

    @PutMapping("/sessoes/{ref}/registro")
    public Detalhe registrar(@PathVariable String ref, @Valid @RequestBody Conclusao dados) {
        return sessoes.registrar(ref, dados);
    }
}
