import { api, ErroApi } from "./api";
import type { Detalhe, Perfil, Historico, Livres, Grade, Painel, Pedido, Regra, Semana } from "@/types/agenda";
import type { Aula } from "@/types/agenda";
import type { Pagina } from "@/types/aluno";

export type DashboardDados = {
  hoje: string; revisao: number; disponibilidadeConfigurada: boolean;
  resumoSemana: { totalAulas: number; realizadas: number; restantes: number; aulasHoje: number;
    pendenciasRegistro: number; alunosAtivos: number; minutosSemanais: number; semPlanoProximos7Dias: number };
  distribuicaoSemana: { data: string; totalAulas: number; realizadas: number; agendadas: number }[];
  proximasAulas: Aula[];
  aulasHoje: Aula[]; pendenciasRegistro: Aula[]; proximasSemPlanejamento: Aula[];
};

export const dashboard = (signal: AbortSignal) => api<DashboardDados>("dashboard", "GET", undefined, signal);

type Lista<T> = { revisao: number; itens: T[] };

async function ativos(signal: AbortSignal) {
  const alunos: Painel["alunos"] = [];
  for (let page = 0; ; page++) {
    const pagina = await api<Pagina>(`alunos?status=ATIVO&size=100&page=${page}`, "GET", undefined, signal);
    alunos.push(...pagina.itens.map(({ id, nome }) => ({ id, nome })));
    if (!pagina.itens.length || alunos.length >= pagina.total) return alunos;
  }
}

export async function carregar(inicio: string, signal: AbortSignal): Promise<Painel> {
  const [semana, grades, regras, alunos] = await Promise.all([
    api<Semana>("agenda/semana?inicio=" + inicio, "GET", undefined, signal),
    api<Lista<Grade>>("grades", "GET", undefined, signal),
    api<Lista<Regra>>("recorrencias?futuras=true", "GET", undefined, signal),
    ativos(signal),
  ]);
  if (semana.revisao !== grades.revisao || semana.revisao !== regras.revisao)
    throw new ErroApi("VERSAO_DESATUALIZADA", "A agenda mudou durante a leitura. Atualize novamente.");
  return { semana, grades: grades.itens, regras: regras.itens, alunos };
}

export const excluirGrade = (id: string, revisao: number) =>
  api<void>(`grades/${id}?revisao=${revisao}`, "DELETE");

export function enviar({ rota, dados }: Pedido, revisao: number) {
  return api<{ revisao: number }>(rota, rota.startsWith("grades/") || /\/(planejamento|registro)$/.test(rota) ? "PUT" : "POST", { ...dados, revisao });
}

export const consultarAula = (ref: string, signal: AbortSignal) =>
  api<{ revisao: number; sessao: Detalhe }>("sessoes/" + ref, "GET", undefined, signal);
export const perfil = (id: string, signal: AbortSignal) =>
  api<Perfil>("alunos/" + id + "/perfil", "GET", undefined, signal);
export function historico(id: string, page: number, signal: AbortSignal, status?: Aula["status"]) {
  const params = new URLSearchParams({ page: String(page), size: "10" });
  if (status) params.set("status", status);
  return api<Historico>("alunos/" + id + "/historico?" + params, "GET", undefined, signal);
}
export const livres = (inicio: string, signal?: AbortSignal) =>
  api<Livres>("agenda/livres?inicio=" + inicio, "GET", undefined, signal);
