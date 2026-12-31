// @vitest-environment jsdom
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { ConfirmModalProvider } from "@/components/ConfirmModalProvider";
import { cleanup, render as montar, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Cadastro } from "@/components/Cadastro";
import type { Aluno } from "@/types/aluno";

const render = (ui: React.ReactElement) => montar(ui, { wrapper: ConfirmModalProvider });

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
});
afterEach(cleanup);

const aluno: Aluno = {
  id: "aluno", versao: 0, nome: "Aluno Teste", status: "ATIVO", nivel: "A2", objetivo: "Viajar",
  cor: "#123456", email: "aluno@example.invalid", whatsapp: null, observacoes: null, observacoesCombinado: null,
};

it.each([true, false])("envia a opção de histórico somente se o nível mudar (%s)", async registrar => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(Response.json(aluno));
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "editar", aluno }} concluir={vi.fn()} />);
  const nivel = screen.getByLabelText("Nível");
  expect(screen.queryByRole("checkbox", { name: /Registrar mudança/ })).toBeNull();
  await user.selectOptions(nivel, "B1");
  await user.selectOptions(nivel, "A2");
  expect(screen.queryByRole("checkbox", { name: /Registrar mudança/ })).toBeNull();
  await user.selectOptions(nivel, "B1");
  const opcao = screen.getByRole("checkbox", { name: /Registrar mudança/ });
  expect((opcao as HTMLInputElement).checked).toBe(true);
  const campo = screen.getByLabelText(/Motivo/);
  expect(campo.getAttribute("maxlength")).toBe("500");
  await user.type(campo, "Marco");
  expect(screen.getByText("5/500")).toBeTruthy();
  if (!registrar) {
    await user.click(opcao);
    expect(screen.queryByLabelText(/Motivo/)).toBeNull();
  }
  await user.click(screen.getByText("Salvar"));
  const dados = JSON.parse(enviar.mock.calls[0][1].body);
  expect(dados).toMatchObject({ nivel: "B1", registrarEvolucaoNivel: registrar });
  expect(dados.observacaoNivel).toBe(registrar ? "Marco" : undefined);
});

it("impede cadastro sem contato", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn();
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "novo" }} concluir={vi.fn()} />);
  await user.type(screen.getByLabelText("Nome"), aluno.nome);
  await user.type(screen.getByLabelText("Objetivo"), aluno.objetivo);
  await user.click(screen.getByText("Salvar"));
  expect(screen.getByRole("alert").textContent).toContain("e-mail ou WhatsApp");
  expect(enviar).not.toHaveBeenCalled();
});

it("permite revisar 409 sem sobrescrever o formulário ou reenviar automaticamente", async () => {
  const user = userEvent.setup();
  const concluir = vi.fn();
  const enviar = vi.fn()
    .mockResolvedValueOnce(Response.json({ revisao: 1, recorrencias: 0, aulasFuturas: 0 }))
    .mockResolvedValueOnce(Response.json({ codigo: "VERSAO_DESATUALIZADA" }, { status: 409 }))
    .mockResolvedValueOnce(Response.json({ ...aluno, versao: 1, nivel: "B2", nome: "Outro nome" }))
    .mockResolvedValueOnce(Response.json({ revisao: 2, recorrencias: 0, aulasFuturas: 0 }))
    .mockResolvedValueOnce(Response.json({ ...aluno, versao: 2 }));
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "editar", aluno }} concluir={concluir} />);
  await user.type(screen.getByLabelText("Objetivo"), " amanhã");
  await user.selectOptions(screen.getByLabelText("Status"), "PAUSADO");
  await user.click(screen.getByText("Salvar"));
  expect((await screen.findByRole("alert")).textContent).toContain("Cadastro desatualizado");
  await user.click(screen.getByText("Revisar alterações"));
  expect(screen.getByRole("alert").textContent).toContain("Outro nome");
  await user.click(screen.getByText("Manter meu formulário"));
  expect(enviar).toHaveBeenCalledTimes(3);
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[4][1].body)).toMatchObject({
    versao: 1, objetivo: "Viajar amanhã", nivel: "A2", nome: aluno.nome, status: "PAUSADO",
  });
  expect(concluir).toHaveBeenCalledOnce();
});

it.each(["PAUSADO", "INATIVO"])("exige confirmação explícita para %s", async status => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(Response.json({
    revisao: 8, recorrencias: 2, aulasFuturas: 3, comPlanejamento: 1,
  })).mockResolvedValueOnce(Response.json({ ...aluno, status }));
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "editar", aluno }} concluir={vi.fn()} />);
  await user.selectOptions(screen.getByLabelText("Status"), status);
  await user.click(screen.getByText("Salvar"));
  expect(enviar.mock.calls[0][0]).toBe("/api/alunos/aluno/impacto-inativacao");
  expect((await screen.findByRole("alert")).textContent).toContain("planejamento");
  expect(enviar).toHaveBeenCalledOnce();
  await user.click(screen.getByText("Confirmar e encerrar vínculos"));
  expect(JSON.parse(enviar.mock.calls[1][1].body)).toMatchObject({
    status, versao: 0, revisao: 8, encerrarVinculosFuturos: true,
  });
});

it("aplica máscara, limita dígitos e envia somente E.164", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValueOnce(Response.json(aluno));
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "editar", aluno }} concluir={vi.fn()} />);
  const campo = screen.getByLabelText("WhatsApp") as HTMLInputElement;
  const pais = screen.getByLabelText("País do WhatsApp") as HTMLSelectElement;
  expect(pais.value).toBe("BR");
  await user.type(campo, "189976548971");
  expect(campo.value).toBe("(18) 99765-4897");
  await user.selectOptions(pais, "US");
  await user.type(campo, "202555");
  await user.click(screen.getByText("Salvar"));
  expect(enviar).not.toHaveBeenCalled();
  await user.type(campo, "0123");
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[0][1].body).whatsapp).toBe("+12025550123");
});

it("aceita contato apenas do responsável e mantém os dois telefones separados", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValue(Response.json(aluno));
  vi.stubGlobal("fetch", enviar);
  render(<Cadastro acao={{ tipo: "editar", aluno: { ...aluno, email: null } }} concluir={vi.fn()} />);
  await user.click(screen.getByLabelText("Aluno menor de idade"));
  const nome = screen.getByLabelText(/Nome do responsável/);
  expect(nome.compareDocumentPosition(screen.getByLabelText("E-mail")) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  await user.type(nome, "Teste");
  await user.click(screen.getByText("Salvar"));
  expect(enviar).not.toHaveBeenCalled();
  await user.type(screen.getByLabelText("WhatsApp do responsável"), "11987654321");
  await user.click(screen.getByText("Salvar"));
  expect(JSON.parse(enviar.mock.calls[0][1].body)).toMatchObject({
    menorDeIdade: true, responsavelNome: "Teste", responsavelWhatsapp: "+5511987654321", whatsapp: null, email: null,
  });
});
