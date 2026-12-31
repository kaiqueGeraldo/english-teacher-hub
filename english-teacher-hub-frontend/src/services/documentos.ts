import { api } from "./api";

export const categorias = {
  CONTRATO: "Contrato", AUTORIZACAO: "Autorização", COMPROVANTE: "Comprovante", MATERIAL: "Material", OUTRO: "Outro",
};
export type Documento = {
  id: string; titulo: string; categoria: keyof typeof categorias; nomeOriginal: string;
  contentType: string; tamanhoBytes: number; criadoEm: string; observacao?: string | null;
};
export type ListaDocumentos = {
  itens: Documento[]; totalDocumentos: number; limiteDocumentos: number;
  bytesUsadosProfessor: number; limiteBytesProfessor: number; limiteBytesArquivo: number;
};

const rota = (id: string) => "alunos/" + id + "/documentos";
export const documentos = (id: string, signal: AbortSignal) => api<ListaDocumentos>(rota(id), "GET", undefined, signal);
export const enviarDocumento = (id: string, dados: FormData) => api<Documento>(rota(id), "POST", dados);
export const excluirDocumento = (id: string, doc: string) => api<void>(rota(id) + "/" + doc, "DELETE");
export const download = (id: string, doc: string, modo: "inline" | "attachment") =>
  "/api/" + rota(id) + "/" + doc + "/download?modo=" + modo;
