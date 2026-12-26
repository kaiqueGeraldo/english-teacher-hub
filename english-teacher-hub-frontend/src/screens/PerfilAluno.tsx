"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { VerPlano } from "@/components/Acompanhamento";
import { brasileira, deslocar, dias } from "@/lib/datas";
import { historico, perfil } from "@/services/agenda";
import { mensagem } from "@/services/api";
import type { Detalhe, Historico, Perfil } from "@/types/agenda";

const estados = { AGENDADA: "Pendente", REALIZADA: "Realizada", CANCELADA: "Cancelada", REMARCADA: "Remarcada" };

function AulaPassada({ aula }: { aula: Detalhe }) {
  const { registro } = aula;
  return <article className="lista p-5 space-y-2 whitespace-pre-wrap">
    <div className="acoes">
      <strong>{brasileira(aula.data)} · {aula.inicio} – {aula.fim}</strong>
      <span className="status">{estados[aula.status]}</span>
    </div>
    {aula.remarcadaDeId && <p>Remarcada de · {aula.remarcadaDeId}</p>}
    {aula.destinoId && <p>Remarcada para · {aula.destinoId}</p>}
    <VerPlano plano={aula.planejamento} />
    {registro && <>
      <p><strong>Resumo</strong> · {registro.resumo}</p>
      {registro.avancos && <p><strong>Avanços</strong> · {registro.avancos}</p>}
      {registro.dificuldades && <p><strong>Dificuldades</strong> · {registro.dificuldades}</p>}
      <p className="muted">{registro.categorias.join(" · ")}</p>
    </>}
  </article>;
}

function Resumo({ dados }: { dados: Perfil }) {
  const { aluno, proximaAula: aula, ultimasDificuldades, recorrencias } = dados;
  return <>
    <div><h1>{aluno.nome}</h1><p>{aluno.nivel} · {aluno.objetivo}</p></div>
    <div className="grid gap-4 md:grid-cols-2">
      <section className="lista p-5 space-y-3">
        <h2>Próxima aula</h2>
        {aula ? <>
          <strong>{brasileira(aula.data)} · {aula.inicio} – {aula.fim}</strong>
          <VerPlano plano={aula.planejamento} />
        </> : <p>Nenhuma aula agendada.</p>}
      </section>
      <section className="lista p-5 space-y-3">
        <h2>Últimos pontos de reforço</h2>
        {!ultimasDificuldades.length && <p>Nenhuma dificuldade registrada.</p>}
        {ultimasDificuldades.map((item, i) => <div key={i}>
          <strong>{brasileira(item.data)}</strong> {item.categorias.join(" · ")}
          <p className="whitespace-pre-wrap">{item.dificuldades}</p>
        </div>)}
      </section>
    </div>
    <section className="lista p-5 space-y-2">
      <h2>Horários fixos atuais e futuros</h2>
      {!recorrencias.length && <p>Nenhum horário fixo.</p>}
      {recorrencias.map(r => <p key={r.id}>{dias[r.diaSemana % 7]} · {r.inicio} – {r.fim}
        {" · desde " + brasileira(r.desde)}{r.ateExclusivo && " até " + brasileira(deslocar(r.ateExclusivo, -1))}</p>)}
    </section>
  </>;
}

export function PerfilAluno({ id }: { id: string }) {
  const [dados, definir] = useState<Perfil>();
  const [pagina, mostrar] = useState<Historico>();
  const [page, mudar] = useState(0);
  const [erro, falhar] = useState("");
  useEffect(() => {
    const controle = new AbortController();
    perfil(id, controle.signal).then(definir).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [id]);
  useEffect(() => {
    const controle = new AbortController();
    historico(id, page, controle.signal).then(p => {
      if (!controle.signal.aborted) mostrar(p);
    }).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [id, page]);
  return <div className="perfil space-y-5">
    <Link href="/alunos" className="underline">Voltar para alunos</Link>
    {erro && <p role="alert">{erro} <button className="neutro" onClick={() => location.reload()}>Recarregar</button></p>}
    {dados ? <Resumo dados={dados} /> : !erro && <p role="status">Carregando perfil…</p>}
    <h2>Histórico de aulas</h2>
    {pagina?.page === page ? <>
      {!pagina.total && <p>Nenhuma aula anterior.</p>}
      {pagina.itens.map(a => <AulaPassada key={a.ref} aula={a} />)}
      {pagina.total > pagina.size && <div className="acoes">
        <button className="neutro" disabled={!page} onClick={() => mudar(page - 1)}>Anterior</button>
        <span>{page + 1} de {Math.ceil(pagina.total / pagina.size)}</span>
        <button className="neutro" disabled={(page + 1) * pagina.size >= pagina.total}
          onClick={() => mudar(page + 1)}>Próxima</button>
      </div>}
    </> : !erro && <p role="status">Carregando histórico…</p>}
  </div>;
}
