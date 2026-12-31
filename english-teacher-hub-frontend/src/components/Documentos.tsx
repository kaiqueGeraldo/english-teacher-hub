import { useEffect, useState, type FormEvent, type ReactNode } from "react";
import { FileImage, FileText, Upload } from "lucide-react";
import { mensagem } from "@/services/api";
import { categorias, documentos, download, enviarDocumento, excluirDocumento,
  type Documento, type ListaDocumentos } from "@/services/documentos";
import { brasileira, hojeSP } from "@/lib/datas";
import { useConfirm } from "./ConfirmModalProvider";
import { Modal } from "./Modal";

function tamanho(bytes: number) {
  const unidade = bytes >= 1048576 ? 2 : bytes >= 1024 ? 1 : 0;
  return (bytes / 1024 ** unidade).toLocaleString("pt-BR", { maximumFractionDigits: 1 }) + [" B", " KB", " MB"][unidade];
}

function Adicionar({ id, lista, fechar }: { id: string; lista: ListaDocumentos; fechar: (salvo: boolean) => void }) {
  const [arquivo, selecionar] = useState<File>();
  const [erro, informar] = useState("");
  const [ocupado, ocupar] = useState(false);
  const limite = tamanho(lista.limiteBytesArquivo);

  function escolher(file?: File) {
    selecionar(undefined);
    informar("");
    if (!file) return;
    if (!file.size || !["image/png", "image/jpeg", "application/pdf"].includes(file.type) ||
        !/\.(pdf|jpe?g|png)$/i.test(file.name)) return informar("Selecione um arquivo PDF, JPG ou PNG válido.");
    if (file.size > lista.limiteBytesArquivo) return informar("O arquivo excede o limite de " + limite + ".");
    if (file.size > lista.limiteBytesProfessor - lista.bytesUsadosProfessor) return informar("Espaço insuficiente.");
    selecionar(file);
  }

  async function enviar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!arquivo || ocupado) return;
    const dados = new FormData(e.currentTarget);
    dados.set("arquivo", arquivo);
    if (!String(dados.get("titulo")).trim()) return informar("Informe o título.");
    ocupar(true);
    try {
      await enviarDocumento(id, dados);
      fechar(true);
    } catch (e) {
      informar(mensagem(e));
      ocupar(false);
    }
  }

  return <Modal tituloId="novo-documento" saindo={false} onClose={() => { if (!ocupado) fechar(false); }}>
    <form className="editor" onSubmit={enviar}>
      <h2 id="novo-documento">Adicionar documento</h2>
      <label className="seletor-documento" onDragOver={e => e.preventDefault()} onDrop={e => {
        e.preventDefault();
        if (!ocupado) escolher(e.dataTransfer.files[0]);
      }}>
        <Upload aria-hidden size={22} />
        {arquivo ? arquivo.name : "Selecione ou arraste um arquivo"}
        <span className="muted">PDF, JPG ou PNG · até {limite}</span>
        <input className="sr-only" type="file" aria-label="Arquivo" accept=".pdf,.jpg,.jpeg,.png"
          disabled={ocupado} onChange={e => { escolher(e.target.files?.[0]); e.target.value = ""; }} />
      </label>
      <label>Título *<input name="titulo" required maxLength={120} /></label>
      <label>Categoria *<select name="categoria" required defaultValue="">
        <option value="" disabled>Selecione</option>
        {Object.entries(categorias).map(([id, nome]) => <option key={id} value={id}>{nome}</option>)}
      </select></label>
      <label>Observação<textarea rows={3} name="observacao" maxLength={300} /></label>
      {erro && <p role="alert">{erro}</p>}
      <div className="acoes justify-end">
        <button type="button" className="neutro" disabled={ocupado} onClick={() => fechar(false)}>Cancelar</button>
        <button className="primario" disabled={!arquivo || ocupado}>{ocupado ? "Enviando…" : "Salvar documento"}</button>
      </div>
    </form>
  </Modal>;
}

function Documentos({ id, lista, atualizar }: { id: string; lista: ListaDocumentos; atualizar: () => void }) {
  const confirmar = useConfirm();
  const [modal, abrir] = useState(false);
  const [erro, informar] = useState("");
  const [ocupado, ocupar] = useState(false);
  const cheio = lista.totalDocumentos >= lista.limiteDocumentos || lista.bytesUsadosProfessor >= lista.limiteBytesProfessor;

  async function remover(doc: Documento) {
    if (!await confirmar({ title: "Excluir documento?", description: doc.titulo + " será excluído permanentemente.",
      variant: "danger", confirmLabel: "Excluir" })) return;
    ocupar(true);
    informar("");
    try {
      await excluirDocumento(id, doc.id);
      atualizar();
    } catch (e) {
      informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  return <section className="lista">
    <div className="acoes justify-between p-4">
      <div><strong>{lista.totalDocumentos} de {lista.limiteDocumentos} documentos</strong>
        <p className="muted">Sua conta · {tamanho(lista.bytesUsadosProfessor)} de {tamanho(lista.limiteBytesProfessor)}</p>
      </div>
      <button className="primario" disabled={cheio || ocupado} onClick={() => abrir(true)}>+ Adicionar documento</button>
    </div>
    {modal && <Adicionar id={id} lista={lista} fechar={salvo => { abrir(false); if (salvo) atualizar(); }} />}
    {erro && <p role="alert">{erro}</p>}
    {!lista.totalDocumentos && <p className="vazio">Nenhum documento adicionado.</p>}
    {lista.itens.map(doc => {
      const Icone = doc.contentType === "application/pdf" ? FileText : FileImage;
      return <article key={doc.id} className="linha-documento">
        <Icone aria-label={doc.contentType === "application/pdf" ? "PDF" : "Imagem"} />
        <div className="min-w-0 wrap-anywhere">
          <div className="acoes"><strong>{doc.titulo}</strong><span className="nivel">{categorias[doc.categoria]}</span></div>
          <p className="muted">{tamanho(doc.tamanhoBytes)} · {brasileira(hojeSP(new Date(doc.criadoEm)))}</p>
          {doc.observacao && <p className="whitespace-pre-wrap">{doc.observacao}</p>}
        </div>
        <div className="acoes">
          <a className="contato" target="_blank" rel="noopener noreferrer" href={download(id, doc.id, "inline")}>Visualizar</a>
          <a className="contato" href={download(id, doc.id, "attachment")}>Baixar</a>
          <button className="excluir" disabled={ocupado} onClick={() => remover(doc)}>Excluir</button>
        </div>
      </article>;
    })}
  </section>;
}

export function AbasAluno({ id, children }: { id: string; children: ReactNode }) {
  const [aberta, mostrar] = useState(false);
  const [versao, atualizar] = useState(0);
  const [lista, definir] = useState<ListaDocumentos>();
  const [erro, informar] = useState("");
  useEffect(() => {
    const controle = new AbortController();
    documentos(id, controle.signal).then(dados => {
      if (!controle.signal.aborted) { definir(dados); informar(""); }
    }).catch(e => { if (!controle.signal.aborted) informar(mensagem(e)); });
    return () => controle.abort();
  }, [id, versao]);

  function recarregar() { atualizar(v => v + 1); }

  return <>
    <div className="abas-aluno" role="group" aria-label="Seções do aluno">
      <button aria-pressed={!aberta} onClick={() => mostrar(false)}>Visão geral e histórico</button>
      <button aria-pressed={aberta} onClick={() => mostrar(true)}>Documentos <span>{lista?.totalDocumentos ?? "–"}</span></button>
    </div>
    {!aberta ? children : erro ? <p role="alert">{erro} <button onClick={recarregar}>Tentar novamente</button></p>
      : lista ? <Documentos id={id} lista={lista} atualizar={recarregar} /> : <p role="status">Carregando documentos…</p>}
  </>;
}
