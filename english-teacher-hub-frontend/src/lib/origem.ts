// Só a configuração do servidor define os destinos confiáveis, inclusive atrás de proxy.
export function origemConfigurada(valor: string | undefined): string | undefined {
  const texto = valor?.trim();
  if (!texto || !/^https?:\/\/[^\s/?#@*\\]+\/?$/i.test(texto) || !URL.canParse(texto)) {
    return undefined;
  }
  const url = new URL(texto);
  const local = ["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  if (url.protocol !== "https:" && (!local || process.env.VERCEL === "1")) return undefined;
  return url.origin;
}
