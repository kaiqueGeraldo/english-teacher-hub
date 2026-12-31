"use client";

import { CircleArrowLeft, Mail, MessageCircle, Trash2 } from "lucide-react";
import { rotulos } from "@/types/agenda";
import { AbasAluno } from "@/components/Documentos";
import { LinhaFixa } from "@/components/HorariosFixos";
import { useToast } from "@/components/Toast";
import Link from "next/link";
import { useEffect, useState } from "react";
import { useConfirm } from "@/components/ConfirmModalProvider";
import { Cadastro } from "@/components/Cadastro";
import { situacoes } from "@/types/aluno";
import { formatarTelefone } from "@/lib/telefone";
import { Origens, VerPlano } from "@/components/Acompanhamento";
import { brasileira } from "@/lib/datas";
import { historico, perfil } from "@/services/agenda";
import { excluirEvolucao, mensagem } from "@/services/api";
import type { Detalhe, Historico, Perfil } from "@/types/agenda";

const estados = { AGENDADA: "Pendente", REALIZADA: "Realizada", CANCELADA: "Cancelada", REMARCADA: "Remarcada" };

const filtros = [
  [undefined, "Todas"], ["REALIZADA", "Realizadas"], ["AGENDADA", "Pendentes"],
  ["CANCELADA", "Canceladas"], ["REMARCADA", "Remarcadas"],
] as const;

function Categorias({ itens }: { itens: (keyof typeof rotulos)[] }) {
  return <div className="acoes">{itens.map(c => <span key={c} className={"chip " + c}>{rotulos[c]}</span>)}</div>;
}

function AbrirAula({ aula, texto }: { aula: Detalhe; texto: string }) {
  return <Link className="acao-aula" href={{ pathname: "/agenda", query: { data: aula.data, aula: aula.ref } }}>
    {texto} →</Link>;
}

function AulaHistorico({ aula }: { aula: Detalhe }) {
  const { registro } = aula;
  return <article className="lista p-5 space-y-2 whitespace-pre-wrap">
    <div className="acoes">
      <strong>{brasileira(aula.data)} · {aula.inicio} – {aula.fim}</strong>
      <span className={"status " + aula.status}>{estados[aula.status]}</span>
    </div>
    {aula.motivo && (aula.status === "CANCELADA" || aula.status === "REMARCADA") &&
      <p className="muted text-sm wrap-anywhere">Motivo · {aula.motivo}</p>}
    <Origens aula={aula} />
    <VerPlano plano={aula.planejamento} />
    {registro && <>
      <p><strong>Resumo</strong> · {registro.resumo}</p>
      {registro.avancos && <p><strong>Avanços</strong> · {registro.avancos}</p>}
      {registro.dificuldades && <p><strong>Dificuldades</strong> · {registro.dificuldades}</p>}
      <Categorias itens={registro.categorias} />
    </>}
    {aula.status === "AGENDADA" && <AbrirAula aula={aula} texto="Registrar aula" />}
    {aula.status === "REALIZADA" && <AbrirAula aula={aula} texto="Corrigir registro" />}
  </article>;
}

function Cabecalho({ aluno, editar }: { aluno: Perfil["aluno"]; editar: () => void }) {
  return <section className="lista p-5">
    <div className="acoes">
      <span aria-hidden className="avatar" style={{ borderColor: aluno.cor, backgroundColor: aluno.cor + "33" }}>
        {aluno.nome.split(/\s+/).slice(0, 2).map(p => p[0]).join("").toUpperCase()}</span>
      <h1>{aluno.nome}</h1>
      <span className="nivel">Nível {aluno.nivel}</span>
      <span className={"status " + aluno.status}>{situacoes[aluno.status]}</span>
      <button className="neutro sm:ml-auto" onClick={editar}>Editar aluno</button>
    </div>
  </section>;
}

function Resumo({ dados }: { dados: Perfil }) {
  const { aluno, proximaAula: aula, ultimasDificuldades, recorrencias, contadores } = dados;
  return <>
    <section className="lista p-5 space-y-4">
      <Contatos whatsapp={aluno.whatsapp} email={aluno.email} />
      {aluno.menorDeIdade && <section className="cartao space-y-2 wrap-anywhere">
        <h2>Responsável</h2>
        <p>{aluno.responsavelNome}{aluno.responsavelParentesco && " · " + aluno.responsavelParentesco}</p>
        <Contatos whatsapp={aluno.responsavelWhatsapp} email={aluno.responsavelEmail} />
      </section>}
      <p className="whitespace-pre-wrap"><strong>Objetivo</strong> · {aluno.objetivo}</p>
      <dl className="cartao grid grid-cols-2 gap-y-3 sm:grid-cols-4 text-center">
        {Object.entries({ Realizadas: contadores.realizadas, Pendentes: contadores.pendentes,
          Canceladas: contadores.canceladas, Remarcadas: contadores.remarcadas })
          .map(([titulo, total]) => <div key={titulo} className="flex flex-col-reverse">
            <dt className="text-xs">{titulo}</dt><dd className="text-xl font-semibold">{total}</dd></div>)}
      </dl>
    </section>
    {(aluno.observacoes || aluno.observacoesCombinado) &&
      <section className="lista p-5 grid gap-4 md:grid-cols-2 whitespace-pre-wrap">
        {aluno.observacoes && <div><h2>Observações</h2>{aluno.observacoes}</div>}
        {aluno.observacoesCombinado && <div><h2>Combinados</h2>{aluno.observacoesCombinado}</div>}
      </section>}
    <div className="grid gap-4 md:grid-cols-2">
      <section className="lista p-5 space-y-3">
        <h2>Próxima aula</h2>
        {aula ? <>
          <strong>{brasileira(aula.data)} · {aula.inicio} – {aula.fim}</strong>
          <Origens aula={aula} />
          <VerPlano plano={aula.planejamento} />
          <AbrirAula aula={aula} texto={aula.planejamento ? "Abrir na agenda" : "Planejar aula"} />
        </> : <p>Nenhuma aula agendada.</p>}
      </section>
      <section className="lista p-5 space-y-3">
        <h2>Últimos pontos de reforço</h2>
        {!ultimasDificuldades.length && <p>Nenhuma dificuldade registrada.</p>}
        {ultimasDificuldades.map((item, i) => <div key={i}>
          <strong>{brasileira(item.data)}</strong> <Categorias itens={item.categorias} />
          <p className="whitespace-pre-wrap">{item.dificuldades}</p>
        </div>)}
      </section>
    </div>
    <section className="lista p-5 space-y-2">
      <h2>Horários fixos atuais e futuros</h2>
      {!recorrencias.length && <p>Nenhum horário fixo.</p>}
      {recorrencias.map(r => <LinhaFixa key={r.id} regra={r} />)}
    </section>
  </>;
}

function Evolucao({ dados, removido }: { dados: Perfil; removido: () => void }) {
  const confirmar = useConfirm();
  const [ocupado, ocupar] = useState(false);
  const [erro, falhar] = useState("");
  const { aluno, evolucoesNivel } = dados;

  async function remover(id: string, descricao: string) {
    if (!await confirmar({
      title: "Remover mudança de nível?", description: descricao + ". O nível atual será mantido.",
      confirmLabel: "Remover", variant: "danger",
    })) return;
    ocupar(true);
    falhar("");
    try {
      await excluirEvolucao(aluno.id, id);
      removido();
    } catch (e) {
      falhar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  return <section className="lista p-5 space-y-2">
    <h2>Evolução de nível</h2>
    {erro && <p role="alert">{erro}</p>}
    {!evolucoesNivel.length
      ? <p className="muted">Nenhuma mudança de nível registrada. Nível atual: {aluno.nivel}.</p>
      : <ol className="ml-1 border-l border-(--line) space-y-3">
        {evolucoesNivel.map(m => {
          const mudanca = m.nivelAnterior + " → " + m.nivelNovo;
          const data = brasileira(m.dataMudanca);
          const descricao = mudanca + " de " + data;
          return <li key={m.id} className="relative pl-4">
            <span aria-hidden className="absolute -left-1 top-3.5 size-2 rounded-full bg-(--green)" />
            <div className="acoes">
              <strong>{mudanca}</strong>
              <time className="muted" dateTime={m.dataMudanca}>{data}</time>
              <button className="icone excluir ml-auto" aria-label={"Remover mudança " + descricao}
                disabled={ocupado} onClick={() => remover(m.id, descricao)}><Trash2 /></button>
            </div>
            {m.observacao && <p className="whitespace-pre-wrap wrap-anywhere">{m.observacao}</p>}
          </li>;
        })}
      </ol>}
  </section>;
}

export function PerfilAluno({ id }: { id: string }) {
  const { toast, anunciar } = useToast();
  const [dados, definir] = useState<Perfil>();
  const [pagina, mostrar] = useState<Historico>();
  const [editando, editar] = useState(false);
  const [versao, atualizar] = useState(0);
  const [page, mudar] = useState(0);
  const [status, filtrar] = useState<Detalhe["status"]>();
  const [erro, falhar] = useState("");
  useEffect(() => {
    const controle = new AbortController();
    perfil(id, controle.signal).then(definir).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [id, versao]);
  useEffect(() => {
    const controle = new AbortController();
    historico(id, page, controle.signal, status).then(p => {
      if (!controle.signal.aborted) mostrar(p);
    }).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [id, page, status]);
  return <div className="perfil space-y-5">
    <Link href="/alunos" className="contato"><CircleArrowLeft size={19} />Alunos</Link>
    {toast}
    {erro && <p role="alert">{erro} <button className="neutro" onClick={() => location.reload()}>Recarregar</button></p>}
    {dados && editando && <Cadastro acao={{ tipo: "editar", aluno: dados.aluno }} concluir={texto => {
      editar(false);
      if (texto) {
        anunciar(texto);
        falhar("");
        atualizar(v => v + 1);
      }
    }} />}
    {!dados && !erro && <p role="status">Carregando perfil…</p>}
    {dados && <Cabecalho aluno={dados.aluno} editar={() => editar(true)} />}
    {dados && <AbasAluno key={id} id={id}>
      <Resumo dados={dados} />
      <Evolucao dados={dados} removido={() => {
        anunciar("Mudança removida do histórico.");
        atualizar(v => v + 1);
      }} />
      <h2>Histórico de aulas</h2>
      <div className="acoes" role="group" aria-label="Filtrar histórico">
        {filtros.map(([valor, titulo]) =>
          <button key={titulo} type="button" className="chip" aria-pressed={status === valor}
            onClick={() => {
              if (valor === status) return;
              mostrar(undefined);
              mudar(0);
              filtrar(valor);
            }}>{titulo}</button>)}
      </div>
      {pagina?.page === page ? <>
        {!pagina.total && <p>{status ? "Nenhuma aula com esse status." : "Nenhuma aula no histórico."}</p>}
        {pagina.itens.map(a => <AulaHistorico key={a.ref} aula={a} />)}
        {pagina.total > pagina.size && <div className="acoes">
          <button className="neutro" disabled={!page} onClick={() => mudar(page - 1)}>Anterior</button>
          <span>{page + 1} de {Math.ceil(pagina.total / pagina.size)}</span>
          <button className="neutro" disabled={(page + 1) * pagina.size >= pagina.total}
            onClick={() => mudar(page + 1)}>Próxima</button>
        </div>}
      </> : !erro && <p role="status">Carregando histórico…</p>}
    </AbasAluno>}
  </div>;
}

function Contatos(aluno: { whatsapp?: string | null; email?: string | null }) {
  return <div className="acoes">
    {aluno.whatsapp && (/^\+[1-9]\d{7,14}$/.test(aluno.whatsapp)
      ? <a className="contato" target="_blank" rel="noopener noreferrer" href={"https://wa.me/" + aluno.whatsapp.slice(1)}>
        <MessageCircle size={17} />{formatarTelefone(aluno.whatsapp)}</a> : <span>{aluno.whatsapp}</span>)}
    {aluno.email && (/^[^\s@:<>"\\\p{Cc}]+@[^\s@:<>"\\\p{Cc}]+$/u.test(aluno.email) && !/%0[ad]/i.test(aluno.email)
      ? <a className="contato" href={"mailto:" + encodeURIComponent(aluno.email).replace("%40", "@")}>
        <Mail size={17} />{aluno.email}</a> : <span>{aluno.email}</span>)}
  </div>;
}
