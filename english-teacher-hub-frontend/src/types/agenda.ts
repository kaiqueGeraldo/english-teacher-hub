export type Horario = { inicio: string; fim: string };
export type Tipo = "BLOQUEADO" | "INTERVALO" | "LIVRE";
export type Faixa = Horario & { diaSemana: number; tipo: Tipo };
export type Grade = Horario & { id?: string; vigenteDesde: string; faixas: Faixa[] };
export type Aula = Horario & {
  ref: string; alunoId: string; nome: string; cor: string; data: string;
  recorrenciaId: string | null; status: "AGENDADA" | "REALIZADA" | "CANCELADA" | "REMARCADA";
};
export type Bloco = Horario & ({ tipo: "AULA"; sessao: Aula } | { tipo: Tipo; sessao: null });
export type Semana = {
  hoje: string; revisao: number; inicio: string; fimExclusivo: string; grade: Grade | null;
  dias: { data: string; blocos: Bloco[] }[];
};
export type Regra = Horario & {
  id: string; alunoId: string; desde: string; ateExclusivo: string | null; diaSemana: number;
};
export type Painel = {
  semana: Semana; grades: Grade[]; regras: Regra[]; alunos: { id: string; nome: string }[];
};
export type Operacao =
  | { tipo: "grade"; grade: Grade }
  | { tipo: "nova"; data: string; horario: Horario; fixa: boolean }
  | { tipo: "aula"; aula: Aula }
  | { tipo: "regra"; regra: Regra };
export type Pedido =
  | { rota: "grades" | `grades/${string}`; dados: Omit<Grade, "id"> }
  | { rota: "recorrencias"; dados: Omit<Regra, "id"> }
  | { rota: `recorrencias/${string}/alteracoes`; dados: Horario & { diaSemana: number; efetivaEm: string } }
  | { rota: `recorrencias/${string}/encerramento`; dados: { efetivaEm: string } }
  | { rota: "sessoes"; dados: Horario & { data: string; alunoId: string; permitirForaDaGrade: boolean } }
  | { rota: `sessoes/${string}/remarcacao`; dados: Horario & { data: string; permitirForaDaGrade: boolean } }
  | { rota: `sessoes/${string}/cancelamento`; dados: Record<string, never> };
