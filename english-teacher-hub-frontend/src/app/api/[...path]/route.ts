import { NextRequest, NextResponse } from "next/server";
import { origemConfigurada } from "@/lib/origem";
import { backend, cookieSessao } from "@/lib/backend";
import { identidade } from "@/lib/sessao";

type Contexto = { params: Promise<{ path: string[] }> };
const headers = { "Cache-Control": "private, no-store" };
const uuid = "[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}";
const ref = `(?:s_${uuid}|r_${uuid}_[0-9]{4}-[0-9]{2}-[0-9]{2})`;
const agenda: Record<string, RegExp> = {
  GET: new RegExp(`^(?:alunos/${uuid}/documentos(?:/${uuid}/download)?|dashboard|agenda/(?:semana|livres)|alunos/${uuid}/(?:perfil|historico|impacto-inativacao)|grades|recorrencias|sessoes/${ref})$`),
  POST: new RegExp(`^(?:alunos/${uuid}/documentos|grades|recorrencias|recorrencias/lote|recorrencias/${uuid}/(?:alteracoes|encerramento)|sessoes|sessoes/${ref}/(?:cancelamento|remarcacao))$`),
  DELETE: new RegExp(`^(?:alunos/${uuid}/documentos/${uuid}|grades/${uuid}|alunos/${uuid}/evolucoes-nivel/${uuid})$`),
  PUT: new RegExp(`^(?:grades/${uuid}|sessoes/${ref}/(?:planejamento|registro))$`),
};
const contas: Record<string, RegExp> = {
  GET: /^(auth\/me|admin\/usuarios)$/,
  POST: new RegExp(`^(auth/alterar-senha|admin/usuarios|admin/usuarios/${uuid}/(?:redefinir-senha|registrar-pagamento|desfazer-pagamento))$`),
  PATCH: new RegExp(`^admin/usuarios/${uuid}/(?:status|assinatura)$`),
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
  const permitida = login || contas[method]?.test(rota)
    || agenda[method]?.test(rota)
    || (rota === "alunos" && ["GET", "POST"].includes(method))
    || (aluno.test(rota) && ["GET", "PUT", "DELETE"].includes(method));
  if (!permitida) return erro(404, "ROTA_INVALIDA", "Rota não encontrada.");
  if (!login && !token) return erro(401, "SEM_SESSAO", "Entre para continuar.");
  try {
    const upload = method === "POST" && rota.endsWith("/documentos");
    const tipo = req.headers.get("content-type") ?? "";
    if (upload && (!req.body || !/^multipart\/form-data\s*;.*boundary=/i.test(tipo))) {
      return erro(400, "FORMATO_INVALIDO", "Envie o arquivo como multipart/form-data.");
    }
    const body = upload ? req.body! : ["POST", "PUT", "PATCH"].includes(method) ? await req.text() : undefined;
    const res = await backend(rota + req.nextUrl.search, login ? undefined : token, method, body, upload ? tipo : undefined);
    const { status } = res;
    if (status === 204) return new NextResponse(null, { status, headers });
    if (res.ok && rota.endsWith("/download")) {
      const binario = new Headers(headers);
      for (const nome of ["Content-Type", "Content-Disposition", "X-Content-Type-Options", "Content-Security-Policy"]) {
        const valor = res.headers.get(nome);
        if (valor) binario.set(nome, valor);
      }
      return new NextResponse(res.body, { status, headers: binario });
    }
    const dados = await res.json().catch(() => {
      if (status === 401) return { codigo: "SEM_SESSAO", mensagem: "Entre novamente." };
      throw new Error();
    });
    if (!res.ok) {
      const { codigo, mensagem, campos, conflitos } = dados;
      const resposta = NextResponse.json({ codigo, mensagem, campos, conflitos }, { status, headers });
      return status === 401 && !login ? sessao(resposta, "") : resposta;
    }
    if (login) {
      const { professor, token } = dados;
      if (typeof token !== "string" || !token || !professor) throw new Error();
      return sessao(NextResponse.json(identidade(professor), { headers }), token);
    }
    return NextResponse.json(rota === "auth/me" ? identidade(dados) : dados, { status, headers });
  } catch {
    return erro(502, "INDISPONIVEL", "Serviço indisponível. Tente novamente.");
  }
}

export { encaminhar as GET, encaminhar as POST, encaminhar as PUT, encaminhar as PATCH, encaminhar as DELETE };
