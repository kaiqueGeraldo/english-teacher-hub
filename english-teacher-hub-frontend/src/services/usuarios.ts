import type { Identidade, Papel } from "@/lib/sessao";
import { api } from "./api";

export type Plano = "FUNDADOR" | "PADRAO" | "ISENTO";
export type Assinatura = {
  plano: Plano; valorMensal: number; proximoVencimento: string | null; observacaoCobranca: string | null;
};
export const situacoes = {
  EM_DIA: "Em dia", VENCE_EM_BREVE: "Vencendo em breve", EM_ATRASO: "Em atraso",
  SEM_VENCIMENTO: "Sem vencimento", ISENTO: "Isento",
};
export type Usuario = Identidade & Assinatura & {
  ultimoPagamentoEm: string | null; vencimentoSugerido: string; situacaoCobranca: keyof typeof situacoes;
  pagamentoId: string | null; vencimentoAnterior: string | null;
  ativo: boolean; criadoEm: string; totalAlunos: number;
};
type Cadastro = Partial<Assinatura> & { nome: string; email: string; papel: Papel; senhaTemporaria: string };
const rota = "admin/usuarios";

export const listarUsuarios = (signal: AbortSignal) => api<Usuario[]>(rota, "GET", undefined, signal);
export const criarUsuario = (dados: Cadastro) => api<Identidade>(rota, "POST", dados);
export const alterarStatus = (id: string, ativo: boolean) => api<void>(rota + "/" + id + "/status", "PATCH", { ativo });
export const redefinirSenha = (id: string, senhaTemporaria: string) =>
  api<void>(rota + "/" + id + "/redefinir-senha", "POST", { senhaTemporaria });

export const salvarAssinatura = (id: string, dados: Assinatura) =>
  api<void>(rota + "/" + id + "/assinatura", "PATCH", dados);
export const registrarPagamento = (id: string, proximoVencimento?: string) =>
  api<void>(rota + "/" + id + "/registrar-pagamento", "POST", { proximoVencimento });
export const desfazerPagamento = (id: string, pagamentoId: string) =>
  api<void>(rota + "/" + id + "/desfazer-pagamento", "POST", { pagamentoId });
