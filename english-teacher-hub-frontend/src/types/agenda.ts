export type Horario = { inicio: string; fim: string };
export type Tipo = "BLOQUEADO" | "INTERVALO" | "LIVRE";
export type Faixa = Horario & { diaSemana: number; tipo: Tipo };
export type Grade = Horario & { id?: string; vigenteDesde: string; faixas: Faixa[] };
export type HorarioFixo = Horario & { diaSemana: number };
export type Aula = Horario & {
  ref: string; alunoId: string; nome: string; cor: string; data: string;
  pendente: boolean; temPlanejamento: boolean; remarcacoesCount: number; origens: (Horario & { data: string; motivo?: string | null })[];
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
  | { tipo: "aula"; aula: Aula; modo?: "planejar" | "registrar" }
  | { tipo: "regra"; regra: Regra };
export const categorias = ["Speaking", "Listening", "Grammar", "Vocabulary", "Pronunciation"] as const;
export const rotulos: Record<typeof categorias[number], string> = {
  Speaking: "Conversação", Listening: "Compreensão auditiva", Grammar: "Gramática",
  Vocabulary: "Vocabulário", Pronunciation: "Pronúncia",
};
export type Plano = { tema: string; materiais: string | null; tarefa: string | null };
export type Registro = { resumo: string; avancos: string | null; dificuldades: string | null;
  categorias: (typeof categorias)[number][] };
export type Detalhe = Aula & { motivo?: string | null; id: string | null; planejamento: Plano | null; registro: Registro | null;
  remarcadaDeId: string | null; destinoId: string | null };
export type Perfil = { aluno: import("./aluno").Aluno; revisao: number; proximaAula: Detalhe | null;
  ultimasDificuldades: { data: string; dificuldades: string; categorias: Registro["categorias"] }[];
  evolucoesNivel: import("./aluno").EvolucaoNivel[];
  contadores: { realizadas: number; pendentes: number; canceladas: number; remarcadas: number };
  recorrencias: Regra[] };
export type Historico = { itens: Detalhe[]; page: number; size: number; total: number };
export type Livres = { revisao: number; inicio: string; dias: { data: string; faixas: Horario[] }[]; texto: string };

export type Pedido =
  | { rota: `sessoes/${string}/planejamento`; dados: Plano }
  | { rota: `sessoes/${string}/registro`; dados: Registro }
  | { rota: "grades" | `grades/${string}`; dados: Omit<Grade, "id"> }
  | { rota: "recorrencias/lote"; dados: Pick<Regra, "alunoId" | "desde" | "ateExclusivo"> & { itens: HorarioFixo[] } }
  | { rota: `recorrencias/${string}/alteracoes`; dados: Horario & { diaSemana: number; efetivaEm: string } }
  | { rota: `recorrencias/${string}/encerramento`; dados: { efetivaEm: string } }
  | { rota: "sessoes"; dados: Horario & { data: string; alunoId: string; permitirForaDaGrade: boolean } }
  | { rota: `sessoes/${string}/remarcacao`; dados: Horario & { motivo?: string; data: string; permitirForaDaGrade: boolean } }
  | { rota: `sessoes/${string}/cancelamento`; dados: { motivo?: string } };
