export type Papel = "ADMIN" | "PROFESSOR";
export type Identidade = { id: string; nome: string; email: string; papel: Papel; precisaTrocarSenha: boolean };

export function identidade(dados: Identidade): Identidade {
  const { id, nome, email, papel, precisaTrocarSenha } = dados;
  if (!id || !nome || !email || !["ADMIN", "PROFESSOR"].includes(papel)
    || typeof precisaTrocarSenha !== "boolean") throw new Error("Identidade inválida");
  return { id, nome, email, papel, precisaTrocarSenha };
}

export function inicio(conta: Identidade) {
  if (conta.precisaTrocarSenha) return "/alterar-senha";
  return conta.papel === "ADMIN" ? "/admin/usuarios" : "/dashboard";
}

export function redirecionar(conta: Identidade, caminho: string) {
  const destino = inicio(conta);
  if (destino === caminho) return null;
  if (!conta.precisaTrocarSenha && conta.papel === "PROFESSOR"
    && /^\/(agenda|alunos|dashboard)(\/|$)/.test(caminho)) return null;
  return destino;
}

export const loginExpirado = "/login?motivo=sessao";
