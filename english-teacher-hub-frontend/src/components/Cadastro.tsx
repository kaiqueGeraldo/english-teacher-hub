import { useState, type FormEvent } from "react";
import { X } from "lucide-react";
import { ErroApi, impacto, mensagem, obter, salvar } from "@/services/api";
import { niveis, situacoes, type Aluno, type DadosAluno, type EdicaoAluno } from "@/types/aluno";

import { useSaida } from "@/hooks/useSaida";
import { Modal } from "./Modal";
import { useConfirm } from "./ConfirmModalProvider";
import { CampoTexto } from "./CampoTexto";
import { WhatsApp } from "./WhatsApp";

export type Acao = { tipo: "novo" } | { tipo: "editar"; aluno: Aluno };
const campos = {
  nome: "Nome", email: "E-mail", whatsapp: "WhatsApp", objetivo: "Objetivo", cor: "Cor",
  nivel: "Nível", status: "Status", observacoes: "Observações", observacoesCombinado: "Combinados",
};
const chaves = Object.keys(campos) as (keyof DadosAluno)[];

function ler(dados: FormData) {
  return Object.fromEntries(chaves.map(key => [key, String(dados.get(key)).trim() || null])) as DadosAluno;
}

function MudancaNivel() {
  const [registrar, marcar] = useState(true);
  return <div className="cartao col-span-full space-y-3">
    <label className="opcao-nivel">
      <input type="checkbox" name="registrarEvolucaoNivel" checked={registrar}
        onChange={e => marcar(e.target.checked)} />
      Registrar mudança no histórico de evolução
    </label>
    {registrar && <CampoTexto nome="observacaoNivel" titulo="Motivo / observação da mudança (opcional)" />}
  </div>;
}

export function Cadastro({ acao, concluir: finalizar }: { acao: Acao; concluir: (texto?: string) => void }) {
  const original = acao.tipo === "novo" ? undefined : acao.aluno;
  const [nivel, selecionarNivel] = useState<string>(original?.nivel ?? niveis[0]);
  const [atual, atualizar] = useState(original);
  const [erro, informar] = useState("");
  const [conflito, desatualizar] = useState(false);
  const [recente, comparar] = useState<Aluno>();
  const [ocupado, ocupar] = useState(false);
  const confirmar = useConfirm();
  const { saindo, fechar: concluir } = useSaida(finalizar);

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
    if (conflito || ocupado || saindo) return;
    const form = new FormData(e.currentTarget);
    const dados: EdicaoAluno = ler(form);
    if (atual && dados.nivel !== atual.nivel) {
      dados.registrarEvolucaoNivel = form.has("registrarEvolucaoNivel");
      if (dados.registrarEvolucaoNivel) dados.observacaoNivel = form.get("observacaoNivel")?.toString().trim() || undefined;
    }
    if (!dados.whatsapp && form.get("telefoneNacional"))
      return informar("Confira o WhatsApp para o país selecionado.");
    if (!dados.nome || !dados.objetivo) return informar("Informe nome e objetivo.");
    if (!dados.email && !dados.whatsapp) return informar("Informe um e-mail ou WhatsApp.");
    return executar(async () => {
      let revisao: number | undefined;
      if (atual && dados.status !== "ATIVO" && dados.status !== atual.status) {
        const resumo = await impacto(atual.id);
        if (resumo.recorrencias || resumo.aulasFuturas) {
          if (!await confirmar({
            title: (dados.status === "PAUSADO" ? "Pausar " : "Inativar ") + dados.nome + "?",
            description: <>
              <div className="cartao">
                <p>Horários fixos a encerrar · <strong>{resumo.recorrencias}</strong></p>
                <p>Aulas futuras já gravadas a desmarcar · <strong>{resumo.aulasFuturas}</strong></p>
              </div>
              {resumo.comPlanejamento > 0 && <p role="alert">Aulas com planejamento que serão canceladas ·
                <strong> {resumo.comPlanejamento}</strong>. Os planos continuarão salvos.</p>}
              <p>Os horários fixos deixarão de gerar aulas. O histórico e as aulas já iniciadas serão mantidos.</p>
            </>,
            cancelLabel: "Voltar à edição", confirmLabel: "Confirmar e encerrar vínculos", variant: "danger",
          })) return;
          revisao = resumo.revisao;
        }
      }
      await salvar(dados, atual, revisao);
      concluir(atual ? "Aluno atualizado." : "Aluno cadastrado.");
    });
  }

  return <Modal tituloId="titulo" saindo={saindo} onClose={() => { if (!ocupado) concluir(); }}>
    <form onSubmit={enviar}>
      <div className="flex items-center justify-between mb-5">
        <h2 id="titulo">{atual ? "Editar aluno" : "Novo aluno"}</h2>
        <button type="button" aria-label="Fechar" className="icone" disabled={ocupado} onClick={() => concluir()}><X /></button>
      </div>
      <fieldset disabled={ocupado} className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <CampoTexto nome="nome" titulo="Nome" valor={original?.nome} amplo />
        <p className="col-span-full muted">Informe pelo menos uma forma de contato.</p>
        <CampoTexto nome="email" titulo="E-mail" valor={original?.email} amplo />
        <WhatsApp original={original?.whatsapp} />
        <div className="col-span-full flex gap-3">
          <label className="flex-1">Nível<select name="nivel" value={nivel} onChange={e => selecionarNivel(e.target.value)}>
            {niveis.map(n => <option key={n}>{n}</option>)}
          </select></label>
          <label className="flex-1">Status<select name="status" defaultValue={original?.status}>
            {Object.entries(situacoes).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select></label>
          <label>Cor<input type="color" name="cor" defaultValue={original?.cor || "#117567"} /></label>
        </div>
        {atual && nivel !== atual.nivel && <MudancaNivel key={atual.nivel} />}
        <CampoTexto nome="objetivo" titulo="Objetivo" valor={original?.objetivo} amplo />
        <CampoTexto nome="observacoes" titulo="Observações" valor={original?.observacoes} />
        <CampoTexto nome="observacoesCombinado" titulo="Combinados" valor={original?.observacoesCombinado} />
      </fieldset>
      {conflito && atual && <div role="alert">
        <strong>Cadastro desatualizado.</strong>
        {recente ? <>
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
        <button className="primario" aria-disabled={ocupado} disabled={conflito}>Salvar</button>
      </div>
    </form>
  </Modal>;
}
