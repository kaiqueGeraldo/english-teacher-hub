import { useEffect, useRef, useState, type FormEvent } from "react";
import { X } from "lucide-react";
import { ErroApi, excluir, impacto, type Impacto, mensagem, obter, salvar } from "@/services/api";
import { niveis, situacoes, type Aluno, type DadosAluno } from "@/types/aluno";

import { CampoTexto } from "./CampoTexto";
import { WhatsApp } from "./WhatsApp";

export type Acao = { tipo: "novo" } | { tipo: "editar" | "excluir"; aluno: Aluno };
const campos = {
  nome: "Nome", email: "E-mail", whatsapp: "WhatsApp", objetivo: "Objetivo", cor: "Cor",
  nivel: "Nível", status: "Status", observacoes: "Observações", observacoesCombinado: "Combinados",
};
const chaves = Object.keys(campos) as (keyof DadosAluno)[];

function ler(dados: FormData) {
  return Object.fromEntries(chaves.map(key => [key, String(dados.get(key)).trim() || null])) as DadosAluno;
}

export function Cadastro({ acao, concluir }: { acao: Acao; concluir: (texto?: string) => void }) {
  const original = acao.tipo === "novo" ? undefined : acao.aluno;
  const [atual, atualizar] = useState(original);
  const [erro, informar] = useState("");
  const [conflito, desatualizar] = useState(false);
  const [recente, comparar] = useState<Aluno>();
  const [ocupado, ocupar] = useState(false);
  const [previa, confirmar] = useState<{ dados: DadosAluno; impacto: Impacto }>();
  const dialog = useRef<HTMLDialogElement>(null);
  const removendo = acao.tipo === "excluir";

  useEffect(() => {
    const el = dialog.current!;
    el.showModal();
    return () => el.close();
  }, []);

  async function executar(operacao: () => Promise<void>) {
    informar("");
    ocupar(true);
    try {
      await operacao();
    } catch (e) {
      if (e instanceof ErroApi && e.codigo === "VERSAO_DESATUALIZADA") desatualizar(true);
      else if (e instanceof ErroApi && e.campos) informar(Object.values(e.campos).join(" ") || mensagem(e));
      else informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  function enviar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (conflito || ocupado) return;
    if (acao.tipo === "excluir") return executar(async () => {
      await excluir(acao.aluno);
      concluir("Aluno excluído.");
    });
    const form = new FormData(e.currentTarget);
    const dados = ler(form);
    if (!dados.whatsapp && form.get("telefoneNacional"))
      return informar("Confira o WhatsApp para o país selecionado.");
    if (!dados.nome || !dados.objetivo) return informar("Informe nome e objetivo.");
    if (!dados.email && !dados.whatsapp) return informar("Informe um e-mail ou WhatsApp.");
    return executar(async () => {
      if (atual && dados.status !== "ATIVO" && dados.status !== atual.status) {
        const resumo = await impacto(atual.id);
        if (resumo.recorrencias || resumo.aulasFuturas) {
          confirmar({ dados, impacto: resumo });
          return;
        }
      }
      await salvar(dados, atual);
      concluir(atual ? "Aluno atualizado." : "Aluno cadastrado.");
    });
  }

  return <dialog ref={dialog} aria-labelledby="titulo" onCancel={e => {
    e.preventDefault();
    if (!ocupado) {
      if (previa) confirmar(undefined);
      else concluir();
    }
  }}>
    {previa && <section className="space-y-4">
      <h2 id="titulo">{previa.dados.status === "PAUSADO" ? "Pausar" : "Inativar"} {previa.dados.nome}?</h2>
      <div className="cartao">
        <p>Horários fixos a encerrar · <strong>{previa.impacto.recorrencias}</strong></p>
        <p>Aulas futuras já gravadas a desmarcar · <strong>{previa.impacto.aulasFuturas}</strong></p>
      </div>
      {previa.impacto.comPlanejamento > 0 && <p role="alert">Atenção! Aulas com planejamento preenchido que serão
        canceladas · <strong>{previa.impacto.comPlanejamento}</strong>. Os planos continuarão salvos.</p>}
      <p>Os horários fixos deixarão de gerar aulas. O histórico e as aulas já iniciadas serão mantidos.</p>
      <div className="acoes justify-end">
        <button type="button" className="neutro" disabled={ocupado} onClick={() => confirmar(undefined)}>Voltar à edição</button>
        <button type="button" className="perigo" disabled={ocupado} onClick={() => executar(async () => {
          try {
            await salvar(previa.dados, atual, previa.impacto.revisao);
            concluir("Aluno atualizado.");
          } finally {
            confirmar(undefined);
          }
        })}>Confirmar e encerrar vínculos</button>
      </div>
    </section>}
    <form hidden={!!previa} onSubmit={enviar}>
      <div className="flex items-center justify-between mb-5">
        <h2 id={previa ? undefined : "titulo"}>{removendo ? "Excluir aluno" : atual ? "Editar aluno" : "Novo aluno"}</h2>
        <button type="button" aria-label="Fechar" className="icone" disabled={ocupado} onClick={() => concluir()}><X /></button>
      </div>
      {removendo ? <p>Excluir <strong>{atual?.nome}</strong>? Essa ação não pode ser desfeita.</p> :
        <fieldset disabled={ocupado} className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <CampoTexto nome="nome" titulo="Nome" valor={original?.nome} amplo />
          <p className="col-span-full muted">Informe pelo menos uma forma de contato.</p>
          <CampoTexto nome="email" titulo="E-mail" valor={original?.email} amplo />
          <WhatsApp original={original?.whatsapp} />
          <div className="col-span-full flex gap-3">
            <label className="flex-1">Nível<select name="nivel" defaultValue={original?.nivel}>
              {niveis.map(n => <option key={n}>{n}</option>)}
            </select></label>
            <label className="flex-1">Status<select name="status" defaultValue={original?.status}>
              {Object.entries(situacoes).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
            </select></label>
            <label>Cor<input type="color" name="cor" defaultValue={original?.cor || "#117567"} /></label>
          </div>
          <CampoTexto nome="objetivo" titulo="Objetivo" valor={original?.objetivo} amplo />
          <CampoTexto nome="observacoes" titulo="Observações" valor={original?.observacoes} />
          <CampoTexto nome="observacoesCombinado" titulo="Combinados" valor={original?.observacoesCombinado} />
        </fieldset>}
      {conflito && atual && <div role="alert">
        <strong>Cadastro desatualizado.</strong>
        {removendo ? " Cancele e confira os dados antes de excluir." : recente ? <>
          <p>Valores alterados no servidor desde que você abriu o cadastro:</p>
          <ul>{chaves.filter(k => atual[k] !== recente[k]).map(k =>
            <li key={k}>{campos[k]}: {recente[k] || "Em branco"}</li>)}</ul>
          <p>Confira os campos acima. Ao salvar, o formulário substituirá a versão no servidor.</p>
          <button type="button" className="neutro" onClick={() => {
            atualizar(recente);
            comparar(undefined);
            desatualizar(false);
          }}>Manter meu formulário</button>
        </> : <>
          <p>Seus dados foram mantidos. Confira as mudanças antes de salvar.</p>
          <button type="button" className="neutro" disabled={ocupado} onClick={() =>
            executar(async () => comparar(await obter(atual.id)))}>Revisar alterações</button>
        </>}
      </div>}
      {erro && <p role="alert">{erro}</p>}
      <div className="flex flex-wrap gap-3 justify-end mt-6">
        <button type="button" className="neutro" disabled={ocupado} onClick={() => concluir()}>Cancelar</button>
        <button className={removendo ? "perigo" : "primario"} disabled={ocupado || conflito}>
          {removendo ? "Confirmar exclusão" : "Salvar"}
        </button>
      </div>
    </form>
  </dialog>;
}
