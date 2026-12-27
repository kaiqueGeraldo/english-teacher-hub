// @vitest-environment jsdom
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Materiais } from "@/components/Acompanhamento";
import { CopiarLivres } from "@/components/CopiarLivres";
import { Dashboard } from "@/screens/Dashboard";
import { HorariosFixos } from "@/components/HorariosFixos";
import { PerfilAluno } from "@/screens/PerfilAluno";
import { EditorAgenda } from "@/components/EditorAgenda";
import { QuadroSemana } from "@/components/Semana";
import { proposta } from "@/components/Disponibilidade";
import type { Aula, Painel, Operacao } from "@/types/agenda";
import { deslocar } from "@/lib/datas";

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

const data = "2026-12-27";
const aula: Aula = { data, ref: "r_teste", nome: "Teste", cor: "#abcd12", alunoId: "a",
  pendente: false, temPlanejamento: false, remarcacoesCount: 0, origens: [],
  inicio: "08:00", fim: "09:30", status: "AGENDADA", recorrenciaId: "r" };
const grade = proposta(data);
const painel: Painel = {
  alunos: [{ id: "a", nome: "Teste" }], grades: [grade],
  regras: [{ ...aula, id: "r", desde: data, ateExclusivo: null, diaSemana: 7 }],
  semana: { hoje: data, inicio: data, fimExclusivo: deslocar(data, 7), grade, revisao: 1,
    dias: Array.from({ length: 7 }, (_, i) => ({ data: deslocar(data, i),
      blocos: i ? [] : [{ ...aula, tipo: "AULA", sessao: aula }] })),
  },
};
const nova: Operacao = { tipo: "nova", data, horario: aula, fixa: false };

it("renderiza os sete dias e uma aula de três blocos com ações separadas", async () => {
  const user = userEvent.setup();
  const abrir = vi.fn();
  render(<QuadroSemana semana={painel.semana} abrir={abrir} />);
  expect(screen.getByText("Sábado")).toBeTruthy();
  const botao = screen.getByRole("button", { name: /Teste/ });
  expect(botao.style.gridRow).toContain("span 3");
  await user.click(botao);
  expect(abrir).toHaveBeenCalledWith({ tipo: "aula", aula });
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ revisao: 1, sessao: aula })));
  render(<EditorAgenda op={{ tipo: "aula", aula }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  expect(screen.getByText("Só esta aula")).toBeTruthy();
  await user.click(screen.getByText(/Alterar horário fixo a partir/));
  expect(screen.getByLabelText("A partir de")).toBeTruthy();
});

it("exige confirmação explícita após indisponibilidade", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn()
    .mockResolvedValueOnce(Response.json({ codigo: "INDISPONIVEL", mensagem: "Intervalo" }, { status: 409 }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  render(<EditorAgenda op={nova} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  await user.selectOptions(screen.getByLabelText("Aluno"), "a");
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[0][1].body).permitirForaDaGrade).toBe(false);
  await user.click(await screen.findByRole("checkbox"));
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[1][1].body).permitirForaDaGrade).toBe(true);
});

it("preserva o formulário e só reenvia após revisão manual", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn()
    .mockResolvedValueOnce(Response.json({ codigo: "VERSAO_DESATUALIZADA", mensagem: "Atualize" }, { status: 409 }))
    .mockResolvedValueOnce(Response.json({ revisao: 3 }));
  vi.stubGlobal("fetch", enviar);
  const atualizar = vi.fn().mockResolvedValue(true);
  const props = { op: nova, atualizar, fechar: vi.fn() };
  const tela = render(<EditorAgenda {...props} painel={painel} />);
  await user.selectOptions(screen.getByLabelText("Aluno"), "a");
  await user.selectOptions(screen.getByLabelText("Fim"), "10:00");
  await user.click(screen.getByText("Salvar"));
  await user.click(await screen.findByText(/Atualizar agenda/));
  tela.rerender(<EditorAgenda {...props} painel={{ ...painel, semana: { ...painel.semana, revisao: 2 } }} />);
  expect(enviar).toHaveBeenCalledTimes(1);
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[1][1].body)).toMatchObject({ revisao: 2, alunoId: "a", fim: "10:00" });
});

it("só cria links explícitos HTTP e HTTPS nos materiais", () => {
  render(<Materiais texto="javascript:alert(1) //teste.invalid https://a.invalid http://b.invalid data:text/plain,teste" />);
  const links = screen.getAllByRole("link") as HTMLAnchorElement[];
  expect(links.map(l => l.hostname)).toEqual(["a.invalid", "b.invalid"]);
  for (const link of links) {
    expect(link.target).toBe("_blank");
    expect(link.rel).toBe("noopener noreferrer");
  }
});

it("edita plano da raiz com a revisão da semana", async () => {
  const user = userEvent.setup();
  const fetch = vi.fn().mockResolvedValueOnce(Response.json({ revisao: 1,
    sessao: { ...aula, planejamento: { tema: "Tema", materiais: null, tarefa: null } } }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", fetch);
  const fechar = vi.fn();
  render(<EditorAgenda op={{ tipo: "aula", aula }} painel={painel} fechar={fechar} atualizar={vi.fn()} />);
  expect(screen.getByRole("link").getAttribute("href")).toBe("/alunos/a");
  await user.type(await screen.findByLabelText("Tema"), " novo");
  await user.click(screen.getByText("Salvar planejamento"));
  expect(fetch.mock.calls[1][0]).toBe("/api/sessoes/r_teste/planejamento");
  expect(fetch.mock.calls[1][1].method).toBe("PUT");
  expect(JSON.parse(fetch.mock.calls[1][1].body)).toMatchObject({ revisao: 1, tema: "Tema novo" });
  expect(fechar).toHaveBeenCalledWith(data);
});

it.each(["AGENDADA", "REALIZADA"] as const)("registra ou corrige aula %s com múltiplas categorias", async status => {
  const user = userEvent.setup();
  const sessao = { ...aula, status, registro: status === "REALIZADA" ? { resumo: "Antes", categorias: [] } : null };
  const fetch = vi.fn().mockResolvedValueOnce(Response.json({ revisao: 1, sessao }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", fetch);
  render(<EditorAgenda op={{ tipo: "aula", aula: sessao }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  if (status === "AGENDADA") await user.click(screen.getByText("Registrar aula"));
  else expect(screen.queryByText("Remarcar")).toBeNull();
  await user.type(await screen.findByLabelText("Resumo"), "Teste");
  await user.click(screen.getByRole("button", { name: "Grammar" }));
  await user.click(screen.getByRole("button", { name: "Speaking" }));
  await user.click(screen.getByText(status === "AGENDADA" ? "Concluir aula" : "Salvar correção"));
  expect(fetch.mock.calls[1][0]).toBe("/api/sessoes/r_teste/registro");
  expect(JSON.parse(fetch.mock.calls[1][1].body)).toMatchObject({
    revisao: 1, categorias: ["Speaking", "Grammar"], resumo: status === "AGENDADA" ? "Teste" : "AntesTeste",
  });
});

it("copia a resposta e oferece seleção manual sem vagas quando a área de transferência falha", async () => {
  const user = userEvent.setup();
  const escrever = vi.spyOn(navigator.clipboard, "writeText").mockResolvedValueOnce()
    .mockRejectedValueOnce(new Error());
  vi.stubGlobal("fetch", vi.fn()
    .mockResolvedValueOnce(Response.json({ dias: [{}], texto: "08:00 às 10:00" }))
    .mockResolvedValueOnce(Response.json({ dias: [], texto: "Sem vagas." })));
  render(<CopiarLivres inicio={data} />);
  await user.click(screen.getByRole("button"));
  expect(escrever).toHaveBeenCalledWith("08:00 às 10:00");
  expect(screen.getByRole("status").textContent).toContain("copiados");
  await user.click(screen.getByRole("button"));
  expect(await screen.findByDisplayValue("Sem vagas.")).toBeTruthy();
  expect(screen.getByRole("status").textContent).toContain("Sem vagas");
});

it("mostra plano, reforços e pagina o histórico", async () => {
  const user = userEvent.setup();
  vi.stubGlobal("fetch", vi.fn()
    .mockResolvedValueOnce(Response.json({ aluno: { nome: "Teste" }, contadores: { realizadas: 2, pendentes: 1, remarcadas: 0 }, recorrencias: [],
      proximaAula: { ...aula, planejamento: { tema: "Conversação" } },
      ultimasDificuldades: [{ data, dificuldades: "Pretérito", categorias: ["Grammar"] }] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 1, total: 2, itens: [aula] }))
    .mockResolvedValueOnce(Response.json({ page: 1, size: 1, total: 2, itens: [{ ...aula, status: "CANCELADA" }] })));
  render(<PerfilAluno id="a" />);
  expect(await screen.findByText(/Conversação/)).toBeTruthy();
  expect(screen.getByText("Pretérito")).toBeTruthy();
  expect(screen.getByText("Pendente")).toBeTruthy();
  await user.click(screen.getByText("Próxima"));
  expect(await screen.findByText("Cancelada")).toBeTruthy();
});

it("abre o perfil e a aula pela lista de preparação do início", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValueOnce(Response.json({
    hoje: data, revisao: 1, aulasHoje: [], pendenciasRegistro: [], proximasSemPlanejamento: [aula],
    resumoSemana: { totalAulas: 1, realizadas: 0, restantes: 1, aulasHoje: 0, pendenciasRegistro: 0, alunosAtivos: 1 },
  })));
  render(<Dashboard />);
  expect(await screen.findByText(/Seu dia está livre/)).toBeTruthy();
  await userEvent.click(screen.getByText(/Sem plano/));
  expect(screen.getByText("Teste").getAttribute("href")).toBe("/alunos/a");
  expect(screen.getByText("Planejar").getAttribute("href")).toContain("aula=r_teste");
});

it("agrupa horários por aluno e permite buscar e editar uma regra", async () => {
  const editar = vi.fn();
  const segunda = { ...painel.regras[0], diaSemana: 1, id: "outra" };
  render(<HorariosFixos painel={{ ...painel, regras: [...painel.regras, segunda] }} editar={editar} />);
  await userEvent.click(screen.getByText("Horários fixos (2)"));
  expect(screen.getAllByText("Teste")).toHaveLength(1);
  const busca = screen.getByLabelText("Buscar por aluno");
  await userEvent.type(busca, "xyz");
  expect(screen.queryByText("SEG")).toBeNull();
  await userEvent.clear(busca);
  await userEvent.click(screen.getByText("SEG"));
  expect(editar).toHaveBeenCalledWith(segunda);
});

it("envia dois dias em uma requisição e converte a data final inclusiva", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  render(<EditorAgenda op={{ ...nova, fixa: true }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  await user.selectOptions(screen.getByLabelText("Aluno"), "a");
  await user.selectOptions(screen.getByLabelText("Dia da semana"), "3");
  await user.selectOptions(screen.getByLabelText("Início"), "19:00");
  await user.click(screen.getByText(/Adicionar dia/));
  await user.selectOptions(screen.getAllByLabelText("Dia da semana")[1], "5");
  await user.selectOptions(screen.getAllByLabelText("Início")[1], "20:00");
  await user.type(screen.getByLabelText(/Último dia/), "2027-12-31");
  await user.click(screen.getByText("Salvar"));
  expect(enviar).toHaveBeenCalledOnce();
  expect(enviar.mock.calls[0][0]).toBe("/api/recorrencias/lote");
  expect(JSON.parse(enviar.mock.calls[0][1].body)).toEqual({
    revisao: 1, alunoId: "a", desde: data, ateExclusivo: "2028-01-01",
    itens: [{ diaSemana: 3, inicio: "19:00", fim: "20:00" }, { diaSemana: 5, inicio: "20:00", fim: "21:00" }],
  });
});

it("abre a célula livre com uma hora e identifica estados e remarcações", async () => {
  const abrir = vi.fn();
  const sessao = { ...aula, pendente: true, remarcacoesCount: 2 };
  render(<QuadroSemana abrir={abrir} semana={{ ...painel.semana, dias: [{ data, blocos: [
    { inicio: "07:00", fim: "07:30", tipo: "LIVRE", sessao: null }, { ...aula, tipo: "AULA", sessao },
  ] }] }} />);
  expect(screen.getByRole("button", { name: /Pendente.*↻ 2x/ })).toBeTruthy();
  await userEvent.click(screen.getByText("Livre"));
  expect(abrir).toHaveBeenCalledWith({ tipo: "nova", data, fixa: false, horario: { inicio: "07:00", fim: "08:00" } });
});
