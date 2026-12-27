export const cookieSessao = "eth_session";

export async function backend(caminho: string, token?: string, method = "GET", body?: string) {
  const base = process.env.BACKEND_API_URL;
  if (!base) throw new Error("BACKEND_API_URL não configurada");
  const headers = new Headers({ Accept: "application/json" });
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (body) headers.set("Content-Type", "application/json");
  return fetch(base.replace(/\/$/, "") + "/" + caminho, {
    headers, method, body, cache: "no-store", redirect: "error",
    signal: AbortSignal.timeout(12000),
  });
}
