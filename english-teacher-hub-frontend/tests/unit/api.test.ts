import { expect, it, vi } from "vitest";
import { excluir, listar } from "@/services/api";
import type { Aluno } from "@/types/aluno";

it("codifica filtros e transmite o sinal de cancelamento para a busca", async () => {
  const enviar = vi.fn().mockResolvedValue(Response.json({ itens: [] }));
  vi.stubGlobal("fetch", enviar);
  const { signal } = new AbortController();
  await listar({ nome: " A & B ", status: "PAUSADO", page: 2 }, signal);
  expect(enviar).toHaveBeenCalledWith("/api/alunos?page=2&size=10&nome=A+%26+B&status=PAUSADO",
    expect.objectContaining({ method: "GET", signal }));
});

it("exclui com versão obrigatória e aceita 204 sem tentar ler JSON", async () => {
  const enviar = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  await excluir({ id: "aluno", versao: 3 } as Aluno);
  expect(enviar).toHaveBeenCalledWith("/api/alunos/aluno?versao=3", expect.objectContaining({ method: "DELETE" }));
});
