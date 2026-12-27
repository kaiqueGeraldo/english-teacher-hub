import { NextRequest } from "next/server";
import { afterEach, expect, it, vi } from "vitest";
import { proxy } from "@/proxy";
import { api } from "@/services/api";
import { inicio, redirecionar, type Identidade } from "@/lib/sessao";

const conta: Identidade = { id: "1", nome: "Teste", email: "a@example.invalid", papel: "ADMIN", precisaTrocarSenha: false };
afterEach(() => { vi.unstubAllGlobals(); vi.unstubAllEnvs(); });

it.each(["ADMIN", "PROFESSOR"] as const)("restringe páginas de %s e prioriza a troca", async papel => {
  const usuario = { ...conta, papel };
  const admin = papel === "ADMIN";
  const destino = admin ? "/admin/usuarios" : "/dashboard";
  expect(inicio(usuario)).toBe(destino);
  for (const rota of ["/dashboard", "/agenda", "/alunos", "/alunos/abc", "/admin/usuarios", "/admin/outro", "/login", "/alterar-senha", "/"]) {
    const permitida = admin ? rota === destino : /^\/(dashboard|agenda|alunos)/.test(rota);
    expect(redirecionar(usuario, rota)).toBe(permitida ? null : destino);
    expect(redirecionar({ ...usuario, precisaTrocarSenha: true }, rota)).toBe(rota === "/alterar-senha" ? null : "/alterar-senha");
  }
  vi.stubEnv("API_BASE_URL", "http://localhost:8080");
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json(usuario)));
  const res = await proxy(new NextRequest("http://localhost:3000" + (admin ? "/agenda" : "/admin/usuarios"),
    { headers: { cookie: "eth_session=teste", "x-hub-conta": "falso" } }));
  expect(res.headers.get("location")).toBe("http://localhost:3000" + destino);
});

it("remove o cookie expirado antes de renderizar a área privada", async () => {
  vi.stubEnv("API_BASE_URL", "http://localhost:8080");
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(null, { status: 401 })));
  const res = await proxy(new NextRequest("http://localhost:3000/dashboard", { headers: { cookie: "eth_session=teste" } }));
  expect(res.headers.get("location")).toBe("http://localhost:3000/login?motivo=sessao");
  expect(res.cookies.get("eth_session")?.value).toBe("");
});

it.each([[401, "SEM_SESSAO", "/login?motivo=sessao"], [403, "TROCA_SENHA_OBRIGATORIA", "/alterar-senha"],
  [403, "PROIBIDO", null]] as const)("trata %s %s no cliente", async (status, codigo, destino) => {
  const replace = vi.fn();
  vi.stubGlobal("window", { location: { replace } });
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ codigo }, { status })));
  await expect(api("dashboard")).rejects.toMatchObject({ codigo });
  if (destino) expect(replace).toHaveBeenCalledWith(destino);
  else expect(replace).not.toHaveBeenCalled();
});
