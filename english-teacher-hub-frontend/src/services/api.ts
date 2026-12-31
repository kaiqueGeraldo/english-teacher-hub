import type { Aluno, EdicaoAluno, Filtros, Pagina } from "@/types/aluno";
import { loginExpirado, type Identidade } from "@/lib/sessao";

export class ErroApi extends Error {
  constructor(public codigo: string, mensagem: string, public campos?: Record<string, string>,
    public conflitos?: { data: string; inicio: string; fim: string; motivo: string }[], public status?: number) {
    super(mensagem);
  }
}

export function mensagem(erro: unknown) {
  return erro instanceof ErroApi ? erro.message : "Falha na conexão. Tente novamente.";
}

export async function api<T>(path: string, method = "GET", data?: unknown, signal?: AbortSignal): Promise<T> {
  const res = await fetch("/api/" + path, {
    method, signal, cache: "no-store",
    ...(data instanceof FormData ? { body: data } : data ? { headers: { "Content-Type": "application/json" }, body: JSON.stringify(data) } : {}),
  });
  if (!res.ok) {
    const erro = await res.json().catch(() => ({}));
    if (res.status === 401 && path !== "auth/login") {
      window.location.replace(path === "auth/alterar-senha" && erro.codigo === "CREDENCIAIS_INVALIDAS"
        ? "/login?motivo=senha" : loginExpirado);
    } else if (res.status === 403 && erro.codigo === "TROCA_SENHA_OBRIGATORIA") {
      window.location.replace("/alterar-senha");
    }
    throw new ErroApi(erro.codigo, erro.mensagem, erro.campos, erro.conflitos, res.status);
  }
  return res.status === 204 ? undefined as T : res.json();
}

export const entrar = (email: string, senha: string) =>
  api<Identidade>("auth/login", "POST", { email, senha });
export const alterarSenha = (senhaAtual: string, novaSenha: string) =>
  api<void>("auth/alterar-senha", "POST", { senhaAtual, novaSenha });
export const sair = () => api<void>("auth/logout", "POST");

export function listar({ nome, status, page }: Filtros, signal: AbortSignal) {
  const params = new URLSearchParams({ page: String(page), size: "10" });
  if (nome.trim()) params.set("nome", nome.trim());
  if (status) params.set("status", status);
  return api<Pagina>(`alunos?${params}`, "GET", undefined, signal);
}

export const obter = (id: string) => api<Aluno>(`alunos/${id}`);
export type Impacto = { revisao: number; recorrencias: number; aulasFuturas: number; comPlanejamento: number };
export const impacto = (id: string) => api<Impacto>(`alunos/${id}/impacto-inativacao`);
export const salvar = (dados: EdicaoAluno, atual?: Aluno, revisao?: number) => atual
  ? api<Aluno>(`alunos/${atual.id}`, "PUT", { ...dados, versao: atual.versao, revisao, encerrarVinculosFuturos: revisao === undefined ? undefined : true })
  : api<Aluno>("alunos", "POST", dados);
export const excluirEvolucao = (alunoId: string, id: string) =>
  api<void>(`alunos/${alunoId}/evolucoes-nivel/${id}`, "DELETE");
export const excluir = ({ id, versao }: Aluno) =>
  api<void>(`alunos/${id}?versao=${versao}`, "DELETE");
