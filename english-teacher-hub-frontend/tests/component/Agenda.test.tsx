// @vitest-environment jsdom
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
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
