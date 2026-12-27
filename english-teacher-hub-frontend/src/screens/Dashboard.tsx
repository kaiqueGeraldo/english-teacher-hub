"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { CalendarDays, NotebookPen, ClipboardList, Users, ArrowRight, Plus } from "lucide-react";
import { PrimeiraGrade } from "@/components/PrimeiraGrade";
import { CopiarLivres } from "@/components/CopiarLivres";
import { brasileira, dias, diaISO, domingo } from "@/lib/datas";
import { dashboard, type DashboardDados } from "@/services/agenda";
import { mensagem } from "@/services/api";
import type { Aula } from "@/types/agenda";

function Aulas({ itens, hoje = false, perfil = false }: { itens: Aula[]; hoje?: boolean; perfil?: boolean }) {
  return <ul className="divide-y divide-(--line)">{itens.map(a => {
    const realizada = a.status === "REALIZADA";
    const acao = realizada ? "Ver registro" : a.pendente ? "Registrar" : a.temPlanejamento ? "Abrir plano" : "Planejar";
    return <li className={hoje || perfil ? "acoes aula-compacta" : "acoes py-3"} key={a.ref}>
      <div className="pl-3 border-l-4 flex-1 min-w-32 wrap-anywhere" style={{ borderColor: a.cor }}>
        <p className="muted tabular-nums">{!hoje && brasileira(a.data) + " · "}{a.inicio} – {a.fim}</p>
        <Link className="font-semibold hover:underline" href={"/alunos/" + a.alunoId}>{a.nome}</Link>
        {(hoje || perfil) && <span className={"situacao " + (a.pendente ? "AGENDADA" : a.temPlanejamento || realizada ? "REALIZADA" : "")}>{realizada ? "Realizada" : a.pendente ? (a.temPlanejamento ? "Pendente · Com plano" : "Pendente · Sem plano") :
          a.temPlanejamento ? "Planejada" : "Sem plano"}{a.remarcacoesCount > 0 && " · Remarcada " + a.remarcacoesCount + "×"}</span>}
      </div>
      {perfil && <Link className="muted hover:underline" href={"/alunos/" + a.alunoId}>Perfil</Link>}
      <Link className="acao-aula" href={{ pathname: "/agenda", query: { data: a.data, aula: a.ref, modo: realizada || a.pendente ? 'registrar' : 'planejar' } }}>
        {acao}<span className="sr-only"> · {a.nome}</span></Link>
    </li>;
  })}</ul>;
}

export function Dashboard() {
  const [dados, definir] = useState<DashboardDados>();
  const [erro, falhar] = useState("");
  const [aba, alternar] = useState<boolean>();
  const tarefas = useRef<HTMLElement>(null);
  useEffect(() => {
    const controle = new AbortController();
    dashboard(controle.signal).then(definir).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, []);
  if (erro) return <p role="alert">{erro} <button className="neutro" onClick={() => location.reload()}>Recarregar</button></p>;
  if (!dados) return <p role="status">Carregando resumo…</p>;
  const { hoje, resumoSemana: r, aulasHoje, pendenciasRegistro, proximasSemPlanejamento } = dados;
  if (dados.disponibilidadeConfigurada === false) return <PrimeiraGrade hoje={hoje} revisao={dados.revisao} />;
  const preparar = aba ?? (!r.pendenciasRegistro && r.semPlanoProximos7Dias > 0);
  const itens = preparar ? proximasSemPlanejamento : pendenciasRegistro;
  const minutos = r.minutosSemanais % 60;
  const duracao = Math.floor(r.minutosSemanais / 60) + "h" + (minutos ? " " + minutos + "min" : "");
  function focar(plano: boolean) {
    alternar(plano);
    tarefas.current?.focus();
  }
  return <div className="inicio space-y-4">
    <div className="acoes justify-between">
      <div><span className="sobretitulo">{dias[diaISO(hoje) % 7]} · {brasileira(hoje)} · São Paulo</span><h1>Início</h1></div>
      <div className="acoes">
        <Link className="acao-aula items-center gap-1 mr-2" href="/agenda">Ver agenda <ArrowRight size={16} /></Link>
        <CopiarLivres inicio={domingo(hoje)} />
        <Link className="primario nova-aula" href="/agenda?nova=1"><Plus size={18} />Nova aula</Link>
      </div>
    </div>
    <div className="indicadores">
      <div className="lista indicador">
        <span><CalendarDays />Aulas na semana</span>
        <strong>{r.totalAulas} <small>· {duracao}</small></strong>
        <small>{r.realizadas} de {r.totalAulas} realizadas</small>
        <progress aria-label="Aulas realizadas" value={r.realizadas} max={r.totalAulas || 1} />
      </div>
      <button className={"lista indicador" + (r.pendenciasRegistro ? " atencao" : "")} onClick={() => focar(false)}>
        <span><ClipboardList />Registros pendentes</span>
        <strong>{r.pendenciasRegistro}</strong><small>Todo o período</small>
      </button>
      <button className="lista indicador" onClick={() => focar(true)}>
        <span><NotebookPen />Sem planejamento (7 dias)</span>
        <strong>{r.semPlanoProximos7Dias}</strong><small>Ver preparação →</small>
      </button>
      <Link className="lista indicador" href="/alunos">
        <span><Users />Alunos ativos</span>
        <strong>{r.alunosAtivos}</strong><small>Ver alunos →</small>
      </Link>
    </div>
    <section className="lista p-3 sm:p-4">
      <h2 className="mb-2">Visão da semana</h2>
      <div className="visao">{dados.distribuicaoSemana.map((dia, i) =>
        <Link key={dia.data} href={"/agenda?data=" + dia.data} aria-current={dia.data === hoje ? "date" : undefined}
          title={brasileira(dia.data) + " · " + dia.realizadas + " realizadas · " + dia.agendadas + " agendadas"}>
          <span>{dias[i].slice(0, 3)} <span className="hidden sm:inline">{dia.data.slice(-2)}</span></span>
          <strong>{dia.totalAulas}</strong><span className="sr-only"> aulas em {brasileira(dia.data)}</span>
        </Link>)}</div>
    </section>
    <div className="grid md:grid-cols-2 gap-4">
      <section className="lista p-4 flex flex-col">
        <h2>Hoje e próximas aulas</h2>
        <div className="fila-aulas" tabIndex={0} role="region" aria-label="Aulas em ordem de horário">
        {aulasHoje.length ? <Aulas itens={aulasHoje} hoje /> : <>
          <p className="cartao my-3">Seu dia está livre.</p>
          {dados.proximasAulas.length ? <Aulas itens={dados.proximasAulas} perfil /> :
            <p className="muted">Nenhuma aula futura agendada.</p>}
        </>}
        </div>
        <Link href="/agenda" className="acao-aula mt-auto border-t border-(--line)">Ver semana completa na agenda →</Link>
      </section>
      <section className="lista p-4" tabIndex={-1} ref={tarefas} aria-labelledby="tarefas">
        <h2 id="tarefas">Pendências e preparação</h2>
        <div className="acoes my-3">
          <button className="chip" aria-pressed={!preparar} onClick={() => alternar(false)}>Registros ({r.pendenciasRegistro})</button>
          <button className="chip" aria-pressed={preparar} onClick={() => alternar(true)}>Sem plano ({r.semPlanoProximos7Dias})</button>
        </div>
        <p className="muted">{preparar ? "Próximos 7 dias" : r.pendenciasRegistro > itens.length ? "10 pendências mais recentes" : "Mais recentes primeiro"}</p>
        {!itens.length && <p className="mt-3">{preparar ? "Nenhuma aula sem plano neste período." : "Registros em dia."}</p>}
        <div key={String(preparar)} className="fila-aulas entrada"><Aulas itens={itens} /></div>
      </section>
    </div>
  </div>;
}
