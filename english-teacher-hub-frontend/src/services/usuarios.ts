import type { Identidade, Papel } from "@/lib/sessao";
import { api } from "./api";

export type Usuario = Identidade & { ativo: boolean; criadoEm: string; totalAlunos: number };
type Cadastro = { nome: string; email: string; papel: Papel; senhaTemporaria: string };
const rota = "admin/usuarios";

export const listarUsuarios = (signal: AbortSignal) => api<Usuario[]>(rota, "GET", undefined, signal);
export const criarUsuario = (dados: Cadastro) => api<Identidade>(rota, "POST", dados);
export const alterarStatus = (id: string, ativo: boolean) => api<void>(rota + "/" + id + "/status", "PATCH", { ativo });
export const redefinirSenha = (id: string, senhaTemporaria: string) =>
  api<void>(rota + "/" + id + "/redefinir-senha", "POST", { senhaTemporaria });
