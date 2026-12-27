import { NextRequest, NextResponse } from "next/server";
import { backend, cookieSessao } from "@/lib/backend";
import { identidade, loginExpirado, redirecionar } from "@/lib/sessao";

export const config = {
  matcher: ["/", "/login", "/alterar-senha", "/dashboard/:path*", "/agenda/:path*", "/alunos/:path*", "/admin/:path*"],
};

export async function proxy(req: NextRequest) {
  const caminho = req.nextUrl.pathname;
  const token = req.cookies.get(cookieSessao)?.value;
  const ir = (rota: string) => NextResponse.redirect(new URL(rota, req.url));
  if (!token) return caminho === "/login" ? NextResponse.next() : ir("/login");

  const res = await backend("auth/me", token).catch(() => null);
  if (res?.status === 401) {
    const resposta = caminho === "/login" && req.nextUrl.searchParams.has("motivo")
      ? NextResponse.next() : ir(loginExpirado);
    resposta.cookies.delete(cookieSessao);
    return resposta;
  }
  if (!res?.ok) return new NextResponse("Serviço indisponível. Tente novamente.", { status: 503 });
  const conta = identidade(await res.json());
  const destino = redirecionar(conta, caminho);
  if (destino) return ir(destino);

  // Sobrescreve qualquer valor externo e reutiliza a única leitura de /me na renderização.
  const headers = new Headers(req.headers);
  headers.set("x-hub-conta", encodeURIComponent(JSON.stringify(conta)));
  return NextResponse.next({ request: { headers } });
}
