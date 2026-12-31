import { origemConfigurada } from "./origem";

export const cookieSessao = "eth_session";

export async function backend(caminho: string, token?: string, method = "GET", body?: string | ReadableStream<Uint8Array>, tipo = "application/json") {
  const base = origemConfigurada(process.env.API_BASE_URL ?? process.env.BACKEND_API_URL);
  if (!base) throw new Error("API_BASE_URL ausente ou inválida");
  const headers = new Headers({ Accept: caminho.includes("/download") ? "*/*" : "application/json" });
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (body) headers.set("Content-Type", tipo);
  return fetch(base + "/" + caminho, {
    ...(typeof body === "object" ? { duplex: "half" } : {}),
    headers, method, body, cache: "no-store", redirect: "error",
    signal: AbortSignal.timeout(caminho.includes("/documentos") ? 30000 : 12000),
  });
}
