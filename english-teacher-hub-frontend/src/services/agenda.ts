import { api, ErroApi } from "./api";
import type { Grade, Painel, Pedido, Regra, Semana } from "@/types/agenda";
import type { Pagina } from "@/types/aluno";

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
    api<Lista<Regra>>("recorrencias", "GET", undefined, signal),
    ativos(signal),
  ]);
  if (semana.revisao !== grades.revisao || semana.revisao !== regras.revisao)
    throw new ErroApi("VERSAO_DESATUALIZADA", "A agenda mudou durante a leitura. Atualize novamente.");
  return { semana, grades: grades.itens, regras: regras.itens, alunos };
}

export function enviar({ rota, dados }: Pedido, revisao: number) {
  return api<{ revisao: number }>(rota, rota.startsWith("grades/") ? "PUT" : "POST", { ...dados, revisao });
}
