// @vitest-environment jsdom
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { ConfirmModalProvider } from "@/components/ConfirmModalProvider";
import { act, cleanup, render as montar, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Materiais } from "@/components/Acompanhamento";
import { CopiarLivres } from "@/components/CopiarLivres";
import { SeletorSemana } from "@/components/SeletorSemana";
import { Agenda } from "@/screens/Agenda";
import { Dashboard } from "@/screens/Dashboard";
import { HorariosFixos } from "@/components/HorariosFixos";
import { PerfilAluno } from "@/screens/PerfilAluno";
import { EditorAgenda } from "@/components/EditorAgenda";
import { QuadroSemana } from "@/components/Semana";
import { proposta } from "@/components/Disponibilidade";
import type { Aula, Painel, Operacao } from "@/types/agenda";
import { deslocar } from "@/lib/datas";

const render = (ui: React.ReactElement) => montar(ui, { wrapper: ConfirmModalProvider });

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
  render(<Materiais texto="javascript:void(0) //teste.invalid https://a.invalid http://b.invalid data:text/plain,teste vbscript:teste https://a.invalid/<teste> https://a.invalid/%0D%0A" />);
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
  const sessao = { ...aula, data: "2020-01-06", status, registro: status === "REALIZADA" ? { resumo: "Antes", categorias: [] } : null };
  const fetch = vi.fn().mockResolvedValueOnce(Response.json({ revisao: 1, sessao }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", fetch);
  render(<EditorAgenda op={{ tipo: "aula", aula: sessao }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  if (status === "AGENDADA") await user.click(screen.getByText("Registrar aula"));
  else expect(screen.queryByText("Remarcar")).toBeNull();
  await user.type(await screen.findByLabelText("Resumo"), "Teste");
  await user.click(screen.getByRole("button", { name: "Gramática" }));
  await user.click(screen.getByRole("button", { name: "Conversação" }));
  await user.click(screen.getByText(status === "AGENDADA" ? "Concluir aula" : "Salvar correção"));
  expect(fetch.mock.calls[1][0]).toBe("/api/sessoes/r_teste/registro");
  expect(JSON.parse(fetch.mock.calls[1][1].body)).toMatchObject({
    revisao: 1, categorias: ["Speaking", "Grammar"], resumo: status === "AGENDADA" ? "Teste" : "AntesTeste",
  });
});

it("navega por semana via teclado, fecha com Escape e atravessa o ano", async () => {
  const user = userEvent.setup();
  const navegar = vi.fn();
  render(<SeletorSemana inicio={data} hoje={data} navegar={navegar} />);
  const periodo = screen.getByText("27/12/2026 – 02/01/2027");
  await user.click(periodo);
  expect(document.activeElement?.getAttribute("aria-pressed")).toBe("true");
  await user.keyboard("{ArrowUp}{Enter}");
  expect(navegar).toHaveBeenCalledWith("2026-12-20");
  await user.click(periodo);
  await user.click(screen.getByLabelText("Próximo mês"));
  expect(screen.getByText(/janeiro de 2027/i)).toBeTruthy();
  await user.keyboard("{Escape}");
  expect(screen.queryByRole("dialog")).toBeNull();
  await user.click(periodo);
  await user.click(screen.getByText("Em 4 semanas"));
  expect(navegar).toHaveBeenLastCalledWith("2027-01-24");
});

it.each([["planejar", "Planejamento"], ["registrar", "Registro da aula"]] as const)(
  "abre automaticamente a aula no modo %s", async (modo, titulo) => {
    vi.stubGlobal("fetch", vi.fn()
      .mockResolvedValueOnce(Response.json(painel.semana))
      .mockResolvedValueOnce(Response.json({ revisao: 1, itens: painel.grades }))
      .mockResolvedValueOnce(Response.json({ revisao: 1, itens: painel.regras }))
      .mockResolvedValueOnce(Response.json({ total: 1, itens: painel.alunos }))
      .mockResolvedValueOnce(Response.json({ revisao: 1, sessao: aula })));
    render(<Agenda referencia={aula.ref} dataInicial={data} modo={modo} />);
    expect(await screen.findByRole("dialog", { name: titulo })).toBeTruthy();
  });

it("consulta a semana seguinte na prévia e só copia após comando explícito", async () => {
  const user = userEvent.setup();
  const escrever = vi.spyOn(navigator.clipboard, "writeText").mockResolvedValueOnce()
    .mockRejectedValueOnce(new Error());
  const consulta = vi.fn()
    .mockResolvedValueOnce(Response.json({ dias: [], texto: "Sem vagas." }))
    .mockResolvedValueOnce(Response.json({ dias: [{ data: "2027-01-04", faixas: [{ inicio: "08:00", fim: "10:00" }] }], texto: "Mensagem original" }));
  vi.stubGlobal("fetch", consulta);
  render(<CopiarLivres inicio={data} />);
  await user.click(screen.getByRole("button"));
  await user.click(await screen.findByText(/Ver próxima semana/));
  expect(consulta.mock.calls[1][0]).toBe("/api/agenda/livres?inicio=2027-01-03");
  expect(await screen.findByText("08:00 às 10:00")).toBeTruthy();
  expect(screen.queryByRole("textbox")).toBeNull();
  await user.click(screen.getByText("Editar texto"));
  await user.type(screen.getByDisplayValue("Mensagem original"), " editada");
  await user.click(screen.getByText("Resumo visual"));
  expect(escrever).not.toHaveBeenCalled();
  await user.click(screen.getByText("Copiar texto"));
  expect(escrever).toHaveBeenCalledWith("Mensagem original editada");
  expect(screen.getByRole("status").textContent).toContain("copiados");
  await user.click(screen.getByText("Copiar texto"));
  expect(screen.getByRole("status").textContent).toContain("manualmente");
});

function renderPerfil() {
  const anterior = fetch;
  vi.stubGlobal("fetch", (url: string, op: RequestInit) => url.endsWith("/documentos")
    ? Promise.resolve(Response.json({ itens: [], totalDocumentos: 0 })) : anterior(url, op));
  render(<PerfilAluno id="a" />);
}

it("remove um marco apenas após confirmar e mantém o nível atual", async () => {
  const user = userEvent.setup();
  const perfil = { aluno: { id: "a", nome: "Teste", nivel: "A2" }, contadores: {}, recorrencias: [],
    ultimasDificuldades: [], evolucoesNivel: [] };
  const enviar = vi.fn()
    .mockResolvedValueOnce(Response.json({ ...perfil, evolucoesNivel: [
      { id: "m", nivelAnterior: "A1", nivelNovo: "A2", dataMudanca: "2026-12-27", observacao: "Marco" },
    ] }))
    .mockResolvedValueOnce(Response.json({ page: 0, total: 0, itens: [] }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }))
    .mockResolvedValueOnce(Response.json(perfil));
  vi.stubGlobal("fetch", enviar);
  renderPerfil();
  expect(await screen.findByText("A1 → A2")).toBeTruthy();
  expect(screen.getByText("Marco")).toBeTruthy();
  expect(screen.getByText("27/12/2026")).toBeTruthy();
  const botao = screen.getByRole("button", { name: /Remover mudança/ });
  await user.click(botao);
  await user.click(screen.getByText("Cancelar"));
  expect(enviar).toHaveBeenCalledTimes(2);
  await user.click(botao);
  await user.click(screen.getByText("Remover"));
  expect(enviar).toHaveBeenCalledWith("/api/alunos/a/evolucoes-nivel/m", expect.objectContaining({ method: "DELETE" }));
  expect(await screen.findByText(/Nível atual: A2/)).toBeTruthy();
});

it("mantém contatos inválidos como texto no perfil", async () => {
  const email = "teste@example.invalid\r\nOutra linha";
  vi.stubGlobal("fetch", vi.fn()
    .mockResolvedValueOnce(Response.json({ aluno: { nome: "Teste", nivel: "A1", email, whatsapp: "+12345678?text=x" },
      evolucoesNivel: [], contadores: {}, recorrencias: [], ultimasDificuldades: [] }))
    .mockResolvedValueOnce(Response.json({ page: 0, total: 0, itens: [] })));
  renderPerfil();
  expect((await screen.findByText(/teste@example.invalid/)).closest("a")).toBeNull();
  expect(screen.getByText("+12345678?text=x").closest("a")).toBeNull();
});

it("filtra cancelamentos futuros no servidor e volta à primeira página", async () => {
  const user = userEvent.setup();
  const cancelada = { ...aula, data: "2099-01-05", status: "CANCELADA", motivo: "Viagem" };
  const consulta = vi.fn()
    .mockResolvedValueOnce(Response.json({ aluno: { nome: "Teste", nivel: "A1" }, evolucoesNivel: [],
      contadores: { realizadas: 0, pendentes: 10, canceladas: 1, remarcadas: 0 },
      recorrencias: [], ultimasDificuldades: [] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 10, total: 11, itens: [cancelada] }))
    .mockResolvedValueOnce(Response.json({ page: 1, size: 10, total: 11, itens: [aula] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 10, total: 1, itens: [cancelada] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 10, total: 0, itens: [] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 10, total: 11, itens: [cancelada] }));
  vi.stubGlobal("fetch", consulta);
  renderPerfil();
  expect(await screen.findByText(/05\/01\/2099/)).toBeTruthy();
  expect(screen.getByText("Canceladas", { selector: "dt" }).nextElementSibling?.textContent).toBe("1");
  await user.click(screen.getByText("Próxima"));
  expect(await screen.findByText("Pendente")).toBeTruthy();
  const filtro = screen.getByRole("button", { name: "Canceladas" });
  await user.click(filtro);
  expect(await screen.findByText("Motivo · Viagem")).toBeTruthy();
  expect(screen.getByText("Cancelada").classList.contains("CANCELADA")).toBe(true);
  expect(filtro.getAttribute("aria-pressed")).toBe("true");
  expect(consulta.mock.calls[3][0]).toBe("/api/alunos/a/historico?page=0&size=10&status=CANCELADA");
  expect(screen.queryByText("Próxima")).toBeNull();
  await user.click(screen.getByRole("button", { name: "Remarcadas" }));
  expect(await screen.findByText("Nenhuma aula com esse status.")).toBeTruthy();
  expect(screen.queryByText("Motivo · Viagem")).toBeNull();
  await user.click(screen.getByRole("button", { name: "Todas" }));
  expect(await screen.findByText("Cancelada")).toBeTruthy();
  expect(consulta.mock.calls[5][0]).toBe("/api/alunos/a/historico?page=0&size=10");
});

it("mostra plano, reforços e pagina o histórico", async () => {
  const user = userEvent.setup();
  vi.stubGlobal("fetch", vi.fn()
    .mockResolvedValueOnce(Response.json({ aluno: { nome: "Teste", nivel: "A1", email: "a+b@example.invalid", whatsapp: "+12025550123" }, evolucoesNivel: [], contadores: { realizadas: 2, pendentes: 1, canceladas: 1, remarcadas: 0 }, recorrencias: [],
      proximaAula: { ...aula, planejamento: { tema: "Conversação" } },
      ultimasDificuldades: [{ data, dificuldades: "Pretérito", categorias: ["Grammar"] }] }))
    .mockResolvedValueOnce(Response.json({ page: 0, size: 1, total: 2, itens: [aula] }))
    .mockResolvedValueOnce(Response.json({ page: 1, size: 1, total: 2, itens: [{ ...aula, status: "CANCELADA", motivo: "Viagem" }] })));
  renderPerfil();
  expect(await screen.findByRole("link", { name: /a\+b@example.invalid/ }).then(a => a.getAttribute("href")))
    .toBe("mailto:a%2Bb@example.invalid");
  expect(document.querySelector('a[href="https://wa.me/12025550123"]')).toBeTruthy();
  expect(await screen.findByText(/Conversação/)).toBeTruthy();
  expect(screen.getByText(/Nenhuma mudança de nível registrada. Nível atual: A1/)).toBeTruthy();
  expect(screen.getByText("Pretérito")).toBeTruthy();
  expect(screen.getByText("Pendente")).toBeTruthy();
  await user.click(screen.getByText("Próxima"));
  expect(await screen.findByText("Cancelada")).toBeTruthy();
  expect(screen.getByText("Motivo · Viagem")).toBeTruthy();
});

it("não publica a sugestão ao abrir o início e orienta a recarregar em caso de conflito", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(Response.json({
    hoje: data, revisao: 0, disponibilidadeConfigurada: false,
  })).mockResolvedValueOnce(Response.json({
    codigo: "VERSAO_DESATUALIZADA", mensagem: "Outra aba já configurou a grade.",
  }, { status: 409 }));
  vi.stubGlobal("fetch", enviar);
  render(<Dashboard />);
  const usar = await screen.findByRole("button", { name: "Usar grade sugerida" });
  expect(enviar).toHaveBeenCalledTimes(1);
  expect(screen.queryByText("Horários livres")).toBeNull();
  await user.click(usar);
  expect(enviar.mock.calls[1][0]).toBe("/api/grades");
  expect(JSON.parse(enviar.mock.calls[1][1].body)).toMatchObject({ revisao: 0, faixas: grade.faixas });
  expect(await screen.findByText("Recarregar agenda")).toBeTruthy();
});

it("abre o perfil e a aula pela lista de preparação do início", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValueOnce(Response.json({
    hoje: data, revisao: 0, disponibilidadeConfigurada: true, aulasHoje: [], pendenciasRegistro: [], proximasSemPlanejamento: [aula],
    proximasAulas: [{ ...aula, nome: "Outro", temPlanejamento: true }],
    distribuicaoSemana: Array.from({ length: 7 }, (_, i) => ({ data: deslocar(data, i), totalAulas: 0 })),
    resumoSemana: { minutosSemanais: 90, semPlanoProximos7Dias: 1, totalAulas: 1, realizadas: 0, restantes: 1, aulasHoje: 0, pendenciasRegistro: 0, alunosAtivos: 1 },
  })));
  render(<Dashboard />);
  expect(await screen.findByText(/Seu dia está livre/)).toBeTruthy();
  expect(screen.getByText("Sem plano (1)").getAttribute("aria-pressed")).toBe("true");
  expect(screen.getByText(/Ver semana completa/).getAttribute("href")).toBe("/agenda");
  expect(screen.getByText("Outro")).toBeTruthy();
  await userEvent.click(screen.getByText("Registros (0)"));
  await userEvent.click(screen.getByText("Sem planejamento (7 dias)"));
  expect(screen.getByText("Teste").getAttribute("href")).toBe("/alunos/a");
  expect(screen.getByText("Planejar").getAttribute("href")).toContain("aula=r_teste");
});

it("agrupa horários por aluno e permite buscar e editar uma regra", async () => {
  const editar = vi.fn();
  const segunda = { ...painel.regras[0], diaSemana: 1, id: "outra" };
  render(<HorariosFixos painel={{ ...painel, regras: [...painel.regras, segunda] }} editar={editar} />);
  await userEvent.click(screen.getByText("Horários fixos (2)"));
  expect(screen.getByText("Teste").getAttribute("href")).toBe("/alunos/a");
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

it("suaviza apenas blocos livres já iniciados em São Paulo", () => {
  vi.useFakeTimers();
  try {
    vi.setSystemTime(new Date("2026-12-27T10:00:00Z"));
    render(<QuadroSemana abrir={vi.fn()} semana={{ ...painel.semana, dias: [{ data, blocos: [
      { inicio: "07:00", fim: "07:30", tipo: "LIVRE", sessao: null },
      { inicio: "07:30", fim: "08:00", tipo: "LIVRE", sessao: null },
    ] }] }} />);
    const [iniciado, futuro] = screen.getAllByText("Livre");
    expect(iniciado.classList.contains("passado")).toBe(true);
    expect(futuro.classList.contains("passado")).toBe(false);
  } finally {
    vi.useRealTimers();
  }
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

it("edita a disponibilidade vigente e confirma exclusão futura com revisão", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  const futura = { ...proposta(deslocar(data, 7)), id: "futura", fim: "22:00" };
  render(<EditorAgenda op={{ tipo: "grade", grade }} painel={{ ...painel, grades: [grade, futura] }}
    fechar={vi.fn()} atualizar={vi.fn()} />);
  expect(screen.queryByLabelText("Domingo de início")).toBeNull();
  await user.selectOptions(screen.getAllByLabelText("Fim")[0], "21:30");
  await user.click(screen.getByText("Editar"));
  expect(screen.getAllByLabelText<HTMLSelectElement>("Fim")[0].value).toBe("22:00");
  await user.click(screen.getByText("Voltar à atual"));
  expect(screen.getAllByLabelText<HTMLSelectElement>("Fim")[0].value).toBe("21:30");
  await user.click(screen.getByText("Excluir"));
  expect(enviar).not.toHaveBeenCalled();
  await user.click(screen.getByText("Confirmar exclusão"));
  expect(enviar).toHaveBeenCalledWith("/api/grades/futura?revisao=1", expect.objectContaining({ method: "DELETE" }));
});

it("abre a versão atual mesmo ao navegar em uma semana futura", async () => {
  const user = userEvent.setup();
  const vigente = { ...grade, id: "base", vigenteDesde: deslocar(data, -7) };
  const inicio = deslocar(data, 7);
  const futura = { ...proposta(inicio), id: "futura", fim: "22:00" };
  const consultar = vi.fn()
    .mockResolvedValueOnce(Response.json({ ...painel.semana, inicio, grade: futura }))
    .mockResolvedValueOnce(Response.json({ revisao: 1, itens: [vigente, futura] }))
    .mockResolvedValueOnce(Response.json({ revisao: 1, itens: painel.regras }))
    .mockResolvedValueOnce(Response.json({ total: 1, itens: painel.alunos }))
    .mockResolvedValueOnce(Response.json({ codigo: "INDISPONIVEL", mensagem: "Conflito" }, { status: 409 }));
  vi.stubGlobal("fetch", consultar);
  render(<Agenda dataInicial={inicio} />);
  await user.click(await screen.findByRole("button", { name: "Disponibilidade" }));
  expect(screen.getAllByLabelText<HTMLSelectElement>("Fim")[0].value).toBe("21:00");
  await user.click(screen.getByLabelText(/Aplicar a partir/));
  expect(screen.getByLabelText<HTMLInputElement>("Domingo de início").value).toBe(deslocar(data, 14));
  await user.click(screen.getByLabelText(/Aplicar a partir/));
  await user.click(screen.getByText("Salvar"));
  expect(consultar.mock.calls[4][0]).toBe("/api/grades");
  expect(consultar.mock.calls[4][1].method).toBe("POST");
  expect(JSON.parse(consultar.mock.calls[4][1].body)).toEqual({ ...grade, revisao: 1 });
  expect(await screen.findByRole("alert")).toBeTruthy();
});

it.each(["SOBREPOSICAO", "FORA_DA_GRADE", "INDISPONIVEL"])("mantém os dados sem propor atualização em %s", async codigo => {
  const user = userEvent.setup();
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ codigo, mensagem: "Conflito" }, { status: 409 })));
  render(<EditorAgenda op={{ ...nova, fixa: codigo === "INDISPONIVEL" }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  await user.selectOptions(screen.getByLabelText("Aluno"), "a");
  await user.click(screen.getByText("Salvar"));
  expect(await screen.findByText(/Nada foi salvo/)).toBeTruthy();
  expect(screen.queryByText(/Atualizar agenda/)).toBeNull();
  expect(screen.getByLabelText<HTMLSelectElement>("Aluno").value).toBe("a");
});

it("encadeia limites, mantém meia hora e sincroniza somente após ativação", async () => {
  const user = userEvent.setup();
  render(<EditorAgenda op={{ tipo: "grade", grade }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  const aplicar = screen.getByText(/Aplicar o mesmo horário/);
  const inicio = screen.getAllByLabelText<HTMLSelectElement>("Início");
  const fim = screen.getAllByLabelText<HTMLSelectElement>("Fim");
  expect(aplicar.getAttribute("aria-pressed")).toBe("false");
  await user.selectOptions(fim[2], "14:00");
  expect(inicio[3].value).toBe("14:00");
  expect(aplicar.getAttribute("aria-pressed")).toBe("false");
  await user.selectOptions(inicio[2], "13:30");
  expect(fim[1].value).toBe("13:30");
  for (const h of ["07:00", "14:00"]) {
    expect(Array.from(inicio[2].options).find(o => o.value === h)?.disabled).toBe(true);
  }
  await user.click(aplicar);
  expect(aplicar.getAttribute("aria-pressed")).toBe("true");
  await user.selectOptions(screen.getByLabelText("Dia da semana"), "5");
  expect(fim[1].value).toBe("13:30");
  await user.selectOptions(screen.getAllByLabelText("Estado")[1], "LIVRE");
  expect(aplicar.getAttribute("aria-pressed")).toBe("true");
});

it("libera o registro às 08:00 de São Paulo com o drawer aberto", async () => {
  vi.useFakeTimers();
  try {
    vi.setSystemTime(new Date("2026-12-27T10:59:59Z"));
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ revisao: 1, sessao: aula })));
    render(<EditorAgenda op={{ tipo: "aula", aula, modo: "registrar" }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
    expect(screen.getByText<HTMLButtonElement>("Aula ainda não iniciada").disabled).toBe(true);
    expect(screen.getByText(/Disponível a partir das 08:00 de 27\/12/)).toBeTruthy();
    await act(async () => { await vi.advanceTimersByTimeAsync(1000); });
    expect(screen.getByText<HTMLButtonElement>("Concluir aula").disabled).toBe(false);
  } finally { vi.useRealTimers(); }
});

it.each(["cancelamento", "remarcacao"])("mostra a origem e envia motivo de %s", async acao => {
  const user = userEvent.setup();
  const sessao = { ...aula, planejamento: { tema: "Teste" }, remarcacoesCount: 1,
    origens: [{ ...aula, motivo: "Anterior" }] };
  const enviar = vi.fn().mockResolvedValueOnce(Response.json({ revisao: 1, sessao }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  render(<EditorAgenda op={{ tipo: "aula", aula }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  await user.click(await screen.findByText(/Remarcada de/));
  expect(screen.getByText("Motivo · Anterior")).toBeTruthy();
  const cancelar = acao === "cancelamento";
  await user.click(screen.getByText(cancelar ? "Cancelar aula" : "Remarcar"));
  if (cancelar) expect(screen.getByText(/possui planejamento salvo/)).toBeTruthy();
  else await user.selectOptions(screen.getByLabelText("Início"), "10:00");
  const campo = screen.getByLabelText<HTMLTextAreaElement>("Motivo (opcional)");
  expect(campo.maxLength).toBe(300);
  await user.type(campo, "Teste");
  expect(screen.getByText("5/300")).toBeTruthy();
  await user.click(screen.getByText(cancelar ? "Revisar cancelamento" : "Salvar"));
  if (cancelar) await user.click(screen.getByText("Confirmar cancelamento"));
  expect(enviar.mock.calls[1][0]).toBe("/api/sessoes/r_teste/" + acao);
  expect(JSON.parse(enviar.mock.calls[1][1].body).motivo).toBe("Teste");
});

it.each(["regra", "aula"] as const)("encerra fixo aberto via %s e orienta sobre plano pendente", async tipo => {
  const user = userEvent.setup();
  const enviar = vi.fn();
  const primeira = { ...aula, data: "2027-01-04" };
  const regra = { ...painel.regras[0], desde: primeira.data, diaSemana: 1 };
  if (tipo === "aula") enviar.mockResolvedValueOnce(Response.json({ revisao: 1, sessao: primeira }));
  enviar.mockResolvedValueOnce(Response.json({ codigo: "PLANO_PENDENTE", mensagem: "Plano",
    conflitos: [{ data: primeira.data, inicio: "08:00", fim: "09:30" }] }, { status: 409 }))
    .mockResolvedValueOnce(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  const fechar = vi.fn();
  render(<EditorAgenda op={tipo === "regra" ? { tipo, regra } : { tipo, aula: primeira }}
    painel={{ ...painel, regras: [regra] }} fechar={fechar} atualizar={vi.fn()} />);
  await user.click(screen.getByText("Encerrar fixo"));
  await user.click(screen.getByText("Revisar encerramento"));
  await user.click(screen.getByText("Confirmar encerramento"));
  expect((await screen.findByRole("alert")).textContent).toContain("remarque");
  expect(fechar).not.toHaveBeenCalled();
  await user.click(screen.getByText("Revisar encerramento"));
  await user.click(screen.getByText("Confirmar encerramento"));
  const [url, op] = enviar.mock.calls.at(-1)!;
  expect(url).toBe("/api/recorrencias/r/encerramento");
  expect(op.method).toBe("POST");
  expect(JSON.parse(op.body)).toEqual({ revisao: 1, efetivaEm: primeira.data });
  expect(fechar).toHaveBeenCalledWith(primeira.data);
});

it("sincroniza o dia selecionado e permite desligar com faixas iguais", async () => {
  const user = userEvent.setup();
  render(<EditorAgenda op={{ tipo: "grade", grade }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  const botao = screen.getByText(/mesmo horário de segunda/);
  const dia = screen.getByLabelText("Dia da semana");
  const estado = () => screen.getAllByLabelText("Estado")[0] as HTMLSelectElement;
  await user.selectOptions(dia, "3");
  await user.selectOptions(estado(), "BLOQUEADO");
  await user.click(botao);
  expect(botao.getAttribute("aria-pressed")).toBe("true");
  await user.selectOptions(dia, "5");
  expect(estado().value).toBe("BLOQUEADO");
  await user.selectOptions(estado(), "INTERVALO");
  await user.click(botao);
  expect(botao.getAttribute("aria-pressed")).toBe("false");
  await user.selectOptions(estado(), "LIVRE");
  for (const d of ["1", "2", "3", "4"]) {
    await user.selectOptions(dia, d);
    expect(estado().value).toBe("INTERVALO");
  }
  expect(botao.getAttribute("aria-pressed")).toBe("false");
});

it("permite dividir faixas até cinco e reabilita o botão após remover", async () => {
  const user = userEvent.setup();
  render(<EditorAgenda op={{ tipo: "grade", grade }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  const adicionar = screen.getByText("Adicionar faixa") as HTMLButtonElement;
  await user.click(adicionar);
  expect(screen.getByText("4 de 5 faixas")).toBeTruthy();
  expect((screen.getByText("Adicionar intervalo") as HTMLButtonElement).disabled).toBe(true);
  await user.click(adicionar);
  expect(adicionar.disabled).toBe(true);
  await user.click(screen.getAllByText("Remover")[0]);
  expect(adicionar.disabled).toBe(false);
  await user.click(adicionar);
  expect(screen.getByText("5 de 5 faixas")).toBeTruthy();
  expect(adicionar.disabled).toBe(true);
});

it("insere intervalos em um dia completo, mantém a cobertura e limita a cinco faixas", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValue(Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  render(<EditorAgenda op={{ tipo: "grade", grade }} painel={painel} fechar={vi.fn()} atualizar={vi.fn()} />);
  const adicionar = screen.getByText("Adicionar faixa") as HTMLButtonElement;
  const pausa = screen.getByText("Adicionar intervalo") as HTMLButtonElement;
  await user.click(screen.getByText(/mesmo horário de segunda/));
  await user.click(pausa);
  expect(screen.getByText("5 de 5 faixas")).toBeTruthy();
  expect(adicionar.disabled && pausa.disabled).toBe(true);
  await user.click(screen.getByText("Salvar"));
  const salvas: typeof grade.faixas = JSON.parse(enviar.mock.calls[0][1].body).faixas;
  expect(salvas).toHaveLength(25);
  for (let d = 1; d <= 5; d++) {
    const faixas = salvas.filter(f => f.diaSemana === d);
    expect(faixas.filter(f => f.tipo === "INTERVALO").length).toBeGreaterThanOrEqual(2);
    expect(faixas[0].inicio).toBe("07:00");
    expect(faixas.at(-1)?.fim).toBe("21:00");
    expect(faixas.every((f, i) => f.inicio < f.fim && (!i || f.inicio === faixas[i - 1].fim))).toBe(true);
  }
});

it("valida o tamanho antes de enviar, exibe e exclui documentos no perfil", async () => {
  const user = userEvent.setup();
  const doc = { id: "d", titulo: "Ficha", categoria: "OUTRO", contentType: "application/pdf",
    tamanhoBytes: 10, criadoEm: "2026-12-20T12:00:00Z", observacao: "Teste de leitura" };
  let itens: typeof doc[] = [];
  const enviar = vi.fn(async (url: string, op: RequestInit) => {
    if (url.endsWith("/perfil")) return Response.json({ aluno: { id: "a", nome: "Teste", nivel: "A1" },
      contadores: {}, recorrencias: [], ultimasDificuldades: [], evolucoesNivel: [] });
    if (url.includes("/historico")) return Response.json({ page: 0, total: 0, itens: [] });
    if (op.method === "POST") { itens = [doc]; return Response.json(doc, { status: 201 }); }
    if (op.method === "DELETE") { itens = []; return new Response(null, { status: 204 }); }
    return Response.json({ itens, totalDocumentos: itens.length, limiteDocumentos: 10, limiteBytesArquivo: 4194304,
      bytesUsadosProfessor: 0, limiteBytesProfessor: 209715200 });
  });
  vi.stubGlobal("fetch", enviar);
  render(<PerfilAluno id="a" />);
  await user.click(await screen.findByRole("button", { name: /Documentos 0/ }));
  expect(screen.queryByText("Histórico de aulas")).toBeNull();
  await user.click(screen.getByText("+ Adicionar documento"));
  const arquivo = screen.getByLabelText("Arquivo");
  await user.upload(arquivo, new File([new Uint8Array(4194305)], "x.pdf", { type: "application/pdf" }));
  expect(screen.getByRole("alert").textContent).toContain("4 MB");
  expect(screen.getByText("Salvar documento").hasAttribute("disabled")).toBe(true);
  await user.upload(arquivo, new File(["%PDF-1.7"], "x.pdf", { type: "application/pdf" }));
  await user.type(screen.getByLabelText(/Título/), "Ficha");
  await user.selectOptions(screen.getByLabelText(/Categoria/), "OUTRO");
  await user.click(screen.getByText("Salvar documento"));
  expect(await screen.findByText("1 de 10 documentos")).toBeTruthy();
  expect(enviar.mock.calls.find(([, op]) => op.method === "POST")?.[1].body).toBeInstanceOf(FormData);
  expect(screen.getByText("Visualizar").getAttribute("href")).toContain("/d/download?modo=inline");
  expect(screen.getByText("Baixar").getAttribute("href")).toContain("modo=attachment");
  await user.click(screen.getByText("Excluir"));
  await user.click(screen.getByRole("dialog").querySelector("button.perigo")!);
  expect(await screen.findByText("0 de 10 documentos")).toBeTruthy();
});
