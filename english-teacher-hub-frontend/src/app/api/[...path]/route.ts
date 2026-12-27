import { NextRequest, NextResponse } from "next/server";
import { origemConfigurada } from "@/lib/origem";
import { backend, cookieSessao } from "@/lib/backend";

type Contexto = { params: Promise<{ path: string[] }> };
const headers = { "Cache-Control": "private, no-store" };
const uuid = "[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}";
const ref = `(?:s_${uuid}|r_${uuid}_[0-9]{4}-[0-9]{2}-[0-9]{2})`;
const agenda: Record<string, RegExp> = {
  GET: new RegExp(`^(?:dashboard|agenda/(?:semana|livres)|alunos/${uuid}/(?:perfil|historico|impacto-inativacao)|grades|recorrencias|sessoes/${ref})$`),
  POST: new RegExp(`^(?:grades|recorrencias|recorrencias/lote|recorrencias/${uuid}/(?:alteracoes|encerramento)|sessoes|sessoes/${ref}/(?:cancelamento|remarcacao))$`),
  DELETE: new RegExp(`^(?:grades/${uuid}|alunos/${uuid}/evolucoes-nivel/${uuid})$`),
  PUT: new RegExp(`^(?:grades/${uuid}|sessoes/${ref}/(?:planejamento|registro))$`),
};
const aluno = /^alunos\/[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i;

function erro(status: number, codigo: string, mensagem: string) {
  return NextResponse.json({ codigo, mensagem }, { status, headers });
}

function sessao(res: NextResponse, valor: string) {
  res.cookies.set(cookieSessao, valor, {
    httpOnly: true, secure: process.env.NODE_ENV === "production",
    sameSite: "lax", path: "/", maxAge: valor ? 86400 : 0,
  });
  return res;
}

async function encaminhar(req: NextRequest, ctx: Contexto) {
  const { method } = req;
  if (method !== "GET" && req.headers.get("origin") !== origemConfigurada(process.env.APP_ORIGIN)) {
    return erro(403, "ORIGEM_INVALIDA", "Origem não autorizada.");
  }
  const rota = (await ctx.params).path.join("/");
  const login = rota === "auth/login" && method === "POST";
  const token = req.cookies.get(cookieSessao)?.value;
  if (rota === "auth/logout" && method === "POST") {
    // O JWT não tem revogação. A saída local independe da disponibilidade do Spring.
    if (token) await backend(rota, token, method).catch(() => undefined);
    return sessao(new NextResponse(null, { status: 204, headers }), "");
  }
  const permitida = login || (rota === "auth/user" && method === "GET")
    || agenda[method]?.test(rota)
    || (rota === "alunos" && ["GET", "POST"].includes(method))
    || (aluno.test(rota) && ["GET", "PUT", "DELETE"].includes(method));
  if (!permitida) return erro(404, "ROTA_INVALIDA", "Rota não encontrada.");
  if (!login && !token) return erro(401, "SEM_SESSAO", "Entre para continuar.");
  try {
    const body = ["POST", "PUT"].includes(method) ? await req.text() : undefined;
    const res = await backend(rota + req.nextUrl.search, login ? undefined : token, method, body);
    const { status } = res;
    if (status === 204) return new NextResponse(null, { status, headers });
    const dados = await res.json();
    if (!res.ok) {
      const { codigo, mensagem, campos, conflitos } = dados;
      return NextResponse.json({ codigo, mensagem, campos, conflitos }, { status, headers });
    }
    if (login) {
      const { professor, token } = dados;
      if (typeof token !== "string" || !token || !professor) throw new Error();
      const { id, email } = professor;
      return sessao(NextResponse.json({ id, email }, { headers }), token);
    }
    return NextResponse.json(dados, { status, headers });
  } catch {
    return erro(502, "INDISPONIVEL", "Serviço indisponível. Tente novamente.");
  }
}

export { encaminhar as GET, encaminhar as POST, encaminhar as PUT, encaminhar as DELETE };
