export const niveis = ["A1", "A2", "B1", "B2", "C1", "C2"] as const;
export const situacoes = { ATIVO: "Ativo", PAUSADO: "Pausado", INATIVO: "Inativo" };
export type Status = keyof typeof situacoes;


export type DadosAluno = {
  menorDeIdade?: boolean;
  responsavelNome?: string | null;
  responsavelParentesco?: string | null;
  responsavelWhatsapp?: string | null;
  responsavelEmail?: string | null;
  nome: string;
  email: string | null;
  whatsapp: string | null;
  nivel: (typeof niveis)[number];
  objetivo: string;
  cor: string;
  status: Status;
  observacoes: string | null;
  observacoesCombinado: string | null;
};

export type EdicaoAluno = DadosAluno & { registrarEvolucaoNivel?: boolean; observacaoNivel?: string };
export type EvolucaoNivel = {
  id: string;
  nivelAnterior: DadosAluno["nivel"];
  nivelNovo: DadosAluno["nivel"];
  dataMudanca: string;
  observacao: string | null;
};

export type Aluno = DadosAluno & { id: string; versao: number };
export type Pagina = { itens: Aluno[]; total: number; page: number; size: number };
export type Filtros = { nome: string; status: Status | ""; page: number };
