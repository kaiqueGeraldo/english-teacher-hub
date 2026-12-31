import { NextRequest } from "next/server";
import { beforeEach, expect, it, vi } from "vitest";
import { DELETE, GET, PATCH, POST, PUT } from "@/app/api/[...path]/route";

const origin = "http://localhost:3000";
const professor = { id: "00000000-0000-4000-a000-000000000001", nome: "Teste", email: "a@example.invalid", papel: "PROFESSOR", precisaTrocarSenha: true };
const ctx = (rota: string) => ({ params: Promise.resolve({ path: rota.split("/") }) });

beforeEach(() => {
  vi.stubEnv("VERCEL", undefined);
  vi.stubEnv("API_BASE_URL", undefined);
  vi.stubEnv("APP_ORIGIN", origin);
  vi.stubEnv("BACKEND_API_URL", "http://localhost:8080");
});

it("bloqueia login com origem externa ou ausente antes de chamar o backend", async () => {
  const enviar = vi.fn();
  vi.stubGlobal("fetch", enviar);
  for (const headers of [new Headers(), new Headers({ origin: "https://externo.invalid" })]) {
    const req = new NextRequest(origin + "/api/auth/login", { method: "POST", headers });
    expect((await POST(req, ctx("auth/login"))).status).toBe(403);
  }
  expect(enviar).not.toHaveBeenCalled();
});

it("recusa mutações autenticadas sem origem válida, inclusive logout", async () => {
  const enviar = vi.fn();
  vi.stubGlobal("fetch", enviar);
  const id = "00000000-0000-4000-a000-000000000001";
  for (const [method, rota, executar] of [
    ["POST", "auth/alterar-senha", POST], ["POST", "admin/usuarios", POST],
    ["PATCH", `admin/usuarios/${id}/status`, PATCH], ["POST", `admin/usuarios/${id}/redefinir-senha`, POST],
    ["PATCH", "admin/usuarios/" + id + "/assinatura", PATCH],
    ["POST", "admin/usuarios/" + id + "/registrar-pagamento", POST],
    ["POST", "admin/usuarios/" + id + "/desfazer-pagamento", POST],
    ["POST", "auth/logout", POST], ["POST", "recorrencias/lote", POST],
    ["POST", "alunos/" + id + "/documentos", POST],
    ["DELETE", "alunos/" + id + "/documentos/" + id, DELETE],
    ["PUT", "alunos/" + id, PUT], ["DELETE", "grades/" + id, DELETE],
  ] as const) {
    for (const origem of [undefined, "https://externo.invalid"]) {
      const headers = new Headers({ cookie: "eth_session=teste" });
      if (origem) headers.set("origin", origem);
      const res = await executar(new NextRequest(origin + "/api/" + rota, { method, headers }), ctx(rota));
      expect(res.status).toBe(403);
      expect(res.headers.has("set-cookie")).toBe(false);
    }
  }
  expect(enviar).not.toHaveBeenCalled();
});

it("encerra a sessão local mesmo sem URL configurada para o Spring", async () => {
  vi.stubEnv("BACKEND_API_URL", "");
  const req = new NextRequest(origin + "/api/auth/logout", {
    method: "POST", headers: { origin, cookie: "eth_session=teste" },
  });
  const res = await POST(req, ctx("auth/logout"));
  expect(res.status).toBe(204);
  expect(res.cookies.get("eth_session")).toMatchObject({ path: "/", value: "", maxAge: 0, httpOnly: true });
});

it("limita o JWT ao cookie privado de 24h em produção", async () => {
  vi.stubEnv("NODE_ENV", "production");
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json({ token: "teste", professor })));
  const req = new NextRequest(origin + "/api/auth/login", { method: "POST", headers: { origin } });
  const res = await POST(req, ctx("auth/login"));
  expect(await res.json()).toEqual(professor);
  expect(res.cookies.get("eth_session")).toMatchObject({
    value: "teste", maxAge: 86400, httpOnly: true, sameSite: "lax", secure: true, path: "/",
  });
});

it("filtra /me e limpa o cookie em 401 autenticado", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValueOnce(Response.json({ ...professor, token: "privado" }))
    .mockResolvedValueOnce(new Response(null, { status: 401 })));
  const req = new NextRequest(origin + "/api/auth/me", { headers: { cookie: "eth_session=teste" } });
  expect(await (await GET(req, ctx("auth/me"))).json()).toEqual(professor);
  const res = await GET(req, ctx("auth/me"));
  expect(res.status).toBe(401);
  expect(res.cookies.get("eth_session")?.maxAge).toBe(0);
});

it("encaminha PATCH de status com corpo e UUID", async () => {
  const rota = `admin/usuarios/${professor.id}/status`;
  const enviar = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  const body = JSON.stringify({ ativo: false });
  const req = new NextRequest(origin + "/api/" + rota, { method: "PATCH", headers: { origin, cookie: "eth_session=teste" }, body });
  expect((await PATCH(req, ctx("admin/usuarios/abc/status"))).status).toBe(404);
  expect((await PATCH(req, ctx(rota))).status).toBe(204);
  expect(enviar).toHaveBeenCalledWith("http://localhost:8080/" + rota, expect.objectContaining({ body, method: "PATCH" }));
});

it("usa somente o cookie para montar Authorization", async () => {
  const enviar = vi.fn().mockResolvedValue(Response.json({ itens: [] }));
  vi.stubGlobal("fetch", enviar);
  const req = new NextRequest(origin + "/api/alunos?page=1", {
    headers: { cookie: "eth_session=teste", authorization: "Bearer externo" },
  });
  await GET(req, ctx("alunos"));
  const [url, opcoes] = enviar.mock.calls[0];
  expect(url).toBe("http://localhost:8080/alunos?page=1");
  expect(opcoes.headers.get("Authorization")).toBe("Bearer teste");
  expect(opcoes.headers.has("Cookie")).toBe(false);
});

it("limpa a sessão mesmo com o token expirado", async () => {
  vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(null, { status: 401 })));
  const req = new NextRequest(origin + "/api/auth/logout", {
    method: "POST", headers: { origin, cookie: "eth_session=expirado" },
  });
  const res = await POST(req, ctx("auth/logout"));
  expect(res.status).toBe(204);
  expect(res.cookies.get("eth_session")).toMatchObject({ value: "", maxAge: 0 });
});

it("encaminha a referência recorrente e preserva conflitos sem expor outras rotas", async () => {
  const ref = "r_00000000-0000-4000-a000-000000000001_2027-01-01";
  const rota = `sessoes/${ref}/remarcacao`;
  const conflito = { codigo: "INDISPONIVEL", mensagem: "Intervalo", conflitos: [
    { data: "2027-01-01", inicio: "11:00", fim: "11:30", motivo: "INDISPONIVEL" },
  ] };
  const enviar = vi.fn().mockResolvedValue(Response.json(conflito, { status: 409 }));
  vi.stubGlobal("fetch", enviar);
  const req = new NextRequest(origin + "/api/" + rota, {
    method: "POST", headers: { origin, cookie: "eth_session=teste" }, body: '{"revisao":1}',
  });
  expect((await POST(req, ctx(`sessoes/${ref}/registro`))).status).toBe(404);
  const res = await POST(req, ctx(rota));
  expect(res.status).toBe(409);
  expect(await res.json()).toEqual(conflito);
  expect(enviar).toHaveBeenCalledTimes(1);
  expect(enviar.mock.calls[0][0]).toBe("http://localhost:8080/" + rota);
});

it("encaminha a revisão na exclusão de uma grade e devolve 204", async () => {
  const rota = "grades/00000000-0000-4000-a000-000000000001";
  const enviar = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  const req = new NextRequest(origin + "/api/" + rota + "?revisao=8", {
    method: "DELETE", headers: { origin, cookie: "eth_session=teste" },
  });
  expect((await DELETE(req, ctx("grades"))).status).toBe(404);
  expect((await DELETE(req, ctx(rota))).status).toBe(204);
  expect(enviar.mock.calls[0][0]).toBe("http://localhost:8080/" + rota + "?revisao=8");
  expect(enviar.mock.calls[0][1].method).toBe("DELETE");
});

it("permite apenas os métodos previstos para acompanhamento e exportação", async () => {
  const id = "00000000-0000-4000-a000-000000000001";
  const enviar = vi.fn(async () => Response.json({ revisao: 2 }));
  vi.stubGlobal("fetch", enviar);
  for (const rota of ["agenda/livres", `alunos/${id}/perfil`, `alunos/${id}/historico`,
    `sessoes/s_${id}/registro`, `sessoes/r_${id}_2027-01-01/planejamento`]) {
    const headers = { origin, cookie: "eth_session=teste" };
    const leitura = !rota.startsWith("sessoes/");
    const url = origin + "/api/" + rota;
    expect((await GET(new NextRequest(url, { headers }), ctx(rota))).status).toBe(leitura ? 200 : 404);
    expect((await PUT(new NextRequest(url, { headers, method: "PUT", body: "{}" }), ctx(rota))).status)
      .toBe(leitura ? 404 : 200);
  }
  expect(enviar).toHaveBeenCalledTimes(5);
});

it.each(["https://hub.vercel.app", "https://aulas.example.org"])("aceita apenas %s atrás do proxy", async (publica) => {
  vi.stubEnv("VERCEL", "1");
  vi.stubEnv("NODE_ENV", "production");
  vi.stubEnv("APP_ORIGIN", publica + "/");
  vi.stubEnv("API_BASE_URL", "https://api.example.org/");
  const enviar = vi.fn().mockResolvedValue(Response.json({ token: "teste", professor }));
  vi.stubGlobal("fetch", enviar);
  const login = (origin: string) => POST(new NextRequest("http://interno/api/auth/login", {
    method: "POST", headers: { origin, "x-forwarded-host": "outro.vercel.app", "x-forwarded-proto": "http" },
  }), ctx("auth/login"));
  expect((await login("https://outro.vercel.app")).status).toBe(403);
  const resposta = await login(publica);
  expect(resposta.cookies.get("eth_session")).toMatchObject({ secure: true, httpOnly: true, sameSite: "lax" });
  expect(enviar).toHaveBeenCalledTimes(1);
  expect(enviar.mock.calls[0][0]).toBe("https://api.example.org/auth/login");
  const saida = await POST(new NextRequest(origin + "/api/auth/logout", {
    method: "POST", headers: { origin: publica },
  }), ctx("auth/logout"));
  expect(saida.cookies.get("eth_session")).toMatchObject({ secure: true, httpOnly: true, sameSite: "lax", maxAge: 0 });
});

it.each(["http://api.example.org", "http://localhost:8080", "https://*.vercel.app",
  "https://usuario@api.example.org", "https://api.example.org/rota", "null", ""])
("recusa configuração inválida na Vercel antes do fetch (%s)", async (valor) => {
  vi.stubEnv("VERCEL", "1");
  const enviar = vi.fn();
  vi.stubGlobal("fetch", enviar);
  vi.stubEnv("APP_ORIGIN", valor);
  const req = new NextRequest(origin + "/api/auth/login", { method: "POST", headers: { origin: valor } });
  expect((await POST(req, ctx("auth/login"))).status).toBe(403);
  vi.stubEnv("API_BASE_URL", valor);
  const leitura = new NextRequest(origin + "/api/alunos", { headers: { cookie: "eth_session=teste" } });
  expect((await GET(leitura, ctx("alunos"))).status).toBe(502);
  expect(enviar).not.toHaveBeenCalled();
});

it("autoriza somente os métodos previstos para cobrança e encerramento", async () => {
  const enviar = vi.fn().mockImplementation(async () => new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  const rotas = [
    ["PATCH", "admin/usuarios/" + professor.id + "/assinatura", PATCH],
    ["POST", "admin/usuarios/" + professor.id + "/registrar-pagamento", POST],
    ["POST", "admin/usuarios/" + professor.id + "/desfazer-pagamento", POST],
    ["POST", "recorrencias/" + professor.id + "/encerramento", POST],
  ] as const;
  for (const [method, rota, executar] of rotas) {
    const headers = { origin, cookie: "eth_session=teste" };
    const url = origin + "/api/" + rota;
    expect((await executar(new NextRequest(url, { method, headers, body: "{}" }), ctx(rota))).status).toBe(204);
    expect((await GET(new NextRequest(url, { headers }), ctx(rota))).status).toBe(404);
  }
  expect(enviar).toHaveBeenCalledTimes(rotas.length);
});

it("repassa o multipart intacto e transmite apenas os headers permitidos no download", async () => {
  const rota = "alunos/" + professor.id + "/documentos";
  const headers = { origin, cookie: "eth_session=teste", "content-type": "multipart/form-data; boundary=abc" };
  const bytes = new Uint8Array([45, 45, 97, 98, 99, 13, 10, 255, 216, 255, 0]);
  const enviar = vi.fn().mockResolvedValueOnce(Response.json({ id: professor.id }, { status: 201 }))
    .mockResolvedValueOnce(new Response(bytes, { headers: {
      "Content-Type": "image/jpeg", "Content-Disposition": "inline", "Content-Security-Policy": "sandbox",
      "X-Content-Type-Options": "nosniff", "X-Interno": "privado",
    } })).mockResolvedValueOnce(new Response(null, { status: 204 })).mockResolvedValueOnce(Response.json({ itens: [] }));
  vi.stubGlobal("fetch", enviar);
  const req = new NextRequest(origin + "/api/" + rota, { method: "POST", headers, body: bytes });
  expect((await POST(req, ctx(rota))).status).toBe(201);
  const op = enviar.mock.calls[0][1];
  expect(op.headers.get("content-type")).toBe(headers["content-type"]);
  expect(new Uint8Array(await new Response(op.body).arrayBuffer())).toEqual(bytes);
  const item = rota + "/" + professor.id;
  const caminho = item + "/download";
  const res = await GET(new NextRequest(origin + "/api/" + caminho + "?modo=inline", { headers }), ctx(caminho));
  expect(enviar.mock.calls[1][0]).toContain("/download?modo=inline");
  expect(res.headers.get("content-type")).toBe("image/jpeg");
  expect(res.headers.get("content-disposition")).toBe("inline");
  expect(res.headers.get("content-security-policy")).toBe("sandbox");
  expect(res.headers.get("x-content-type-options")).toBe("nosniff");
  expect(res.headers.get("cache-control")).toBe("private, no-store");
  expect(res.headers.has("x-interno")).toBe(false);
  expect(new Uint8Array(await res.arrayBuffer())).toEqual(bytes);
  expect((await DELETE(new NextRequest(origin + "/api/" + item, { method: "DELETE", headers }), ctx(item))).status).toBe(204);
  expect((await GET(new NextRequest(origin + "/api/" + rota, { headers }), ctx(rota))).status).toBe(200);
});
