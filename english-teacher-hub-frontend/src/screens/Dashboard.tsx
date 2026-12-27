"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { CalendarDays, CircleCheck, ClipboardList, Users, ArrowRight } from "lucide-react";
import { brasileira, dias, diaISO } from "@/lib/datas";
import { dashboard, type DashboardDados } from "@/services/agenda";
import { mensagem } from "@/services/api";
import type { Aula } from "@/types/agenda";

function Aulas({ itens, hoje = false }: { itens: Aula[]; hoje?: boolean }) {
  return <ul className="divide-y divide-(--line)">{itens.map(a => {
    const realizada = a.status === "REALIZADA";
    const acao = realizada ? "Ver registro" : a.pendente ? "Registrar" : a.temPlanejamento ? "Abrir plano" : "Planejar";
    return <li className="acoes py-3" key={a.ref}>
      <div className="pl-3 border-l-4 flex-1 min-w-32 wrap-anywhere" style={{ borderColor: a.cor }}>
        <p className="muted tabular-nums">{!hoje && brasileira(a.data) + " · "}{a.inicio} – {a.fim}</p>
        <Link className="font-semibold hover:underline" href={"/alunos/" + a.alunoId}>{a.nome}</Link>
        {hoje && <p className="muted">{realizada ? "Realizada" : a.pendente ? "Registro pendente" :
          a.temPlanejamento ? "Planejada" : "Sem plano"}{a.remarcacoesCount > 0 && " · Remarcada " + a.remarcacoesCount + "×"}</p>}
      </div>
      <Link className="acao-aula" href={{ pathname: "/agenda", query: { data: a.data, aula: a.ref } }}>
        {acao}<span className="sr-only"> · {a.nome}</span></Link>
    </li>;
  })}</ul>;
}

export function Dashboard() {
  const [dados, definir] = useState<DashboardDados>();
  const [erro, falhar] = useState("");
  const [preparar, alternar] = useState(false);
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
  const itens = preparar ? proximasSemPlanejamento : pendenciasRegistro;
  const cards = [
    [CalendarDays, "Aulas na semana", r.totalAulas, r.restantes + " por iniciar"],
    [CircleCheck, "Realizadas", r.realizadas, "Nesta semana"],
    [ClipboardList, "Registros pendentes", r.pendenciasRegistro, "Todo o período"],
    [Users, "Alunos ativos", r.alunosAtivos, "No cadastro"],
  ] as const;
  return <div className="space-y-5">
    <div><span className="sobretitulo">{dias[diaISO(hoje) % 7]} · {brasileira(hoje)} · São Paulo</span><h1>Início</h1></div>
    <dl className="grid grid-cols-2 lg:grid-cols-4 gap-3">
      {cards.map(([Icone, nome, valor, detalhe]) => <div key={nome} className="lista p-4">
        <dt className="flex items-center gap-2 text-sm font-semibold"><Icone className="shrink-0 text-(--green)" size={18} />{nome}</dt>
        <dd className="text-3xl font-semibold mt-2">{valor}</dd><dd className="muted">{detalhe}</dd>
      </div>)}
    </dl>
    <div className="grid md:grid-cols-2 gap-5 items-start">
      <section className="lista p-5">
        <div className="acoes justify-between"><h2>Aulas de hoje ({r.aulasHoje})</h2>
          <Link className="acao-aula inline-flex items-center gap-1" href="/agenda">Abrir agenda <ArrowRight size={16} /></Link></div>
        {!aulasHoje.length && <p className="muted mt-4">Seu dia está livre. Abra a agenda para marcar uma aula.</p>}
        <Aulas itens={aulasHoje} hoje />
      </section>
      <section className="lista p-5">
        <h2>Pendências e preparação</h2>
        <div className="acoes my-3">
          <button className="chip" aria-pressed={!preparar} onClick={() => alternar(false)}>Registros ({r.pendenciasRegistro})</button>
          <button className="chip" aria-pressed={preparar} onClick={() => alternar(true)}>Sem plano ({proximasSemPlanejamento.length})</button>
        </div>
        <p className="muted">{preparar ? "Próximos 7 dias" : r.pendenciasRegistro > itens.length ? "10 pendências mais recentes" : "Mais recentes primeiro"}</p>
        {!itens.length && <p className="mt-3">{preparar ? "Nenhuma aula sem plano neste período." : "Registros em dia."}</p>}
        <Aulas itens={itens} />
      </section>
    </div>
  </div>;
}
