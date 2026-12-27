import Link from "next/link";
import { useRef, useState } from "react";
import { Repeat2, X } from "lucide-react";
import { brasileira, deslocar, dias } from "@/lib/datas";
import type { Painel, Regra } from "@/types/agenda";

export function LinhaFixa({ regra: r }: { regra: Regra }) {
  const dia = dias[r.diaSemana % 7];
  return <span className="acoes py-1">
    <span className="chip" title={dia}>{dia.slice(0, 3).toUpperCase()}</span>
    <strong>{r.inicio} – {r.fim}</strong>
    <span className="muted">Desde {brasileira(r.desde)} · {r.ateExclusivo
      ? "Até " + brasileira(deslocar(r.ateExclusivo, -1)) : "Sem data final"}</span>
  </span>;
}

export function HorariosFixos({ painel, editar }: { painel: Painel; editar: (r: Regra) => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [busca, buscar] = useState("");
  const [aberto, abrir] = useState(false);
  const grupos = new Map<string, Regra[]>();
  if (aberto) for (const r of painel.regras) {
    const grupo = grupos.get(r.alunoId) ?? [];
    grupo.push(r);
    grupos.set(r.alunoId, grupo);
  }
  const alunos = painel.alunos.filter(a => grupos.has(a.id) && a.nome.toLowerCase().includes(busca.trim().toLowerCase()));
  return <>
    <button className="neutro" onClick={() => {
      buscar("");
      abrir(true);
      dialog.current?.showModal();
    }}><Repeat2 />Horários fixos ({painel.regras.length})</button>
    <dialog ref={dialog} aria-labelledby="fixos" onClose={() => abrir(false)}>
      <div className="acoes justify-between mb-3"><h2 id="fixos">Horários fixos</h2>
        <button className="icone" aria-label="Fechar" onClick={() => dialog.current?.close()}><X /></button></div>
      <input type="search" placeholder="Buscar por aluno" aria-label="Buscar por aluno" value={busca}
        onChange={e => buscar(e.target.value)} />
      {!alunos.length && <p className="muted mt-4">{busca ? "Nenhum aluno encontrado." : "Use Nova aula e Toda semana para criar um horário."}</p>}
      {alunos.map(a => <section className="mt-4 space-y-2" key={a.id}>
        <h3 className="font-semibold wrap-anywhere"><Link className="hover:underline text-(--green)" href={"/alunos/" + a.id}>{a.nome}</Link></h3>
        {grupos.get(a.id)?.map(r => <button key={r.id} className="neutro w-full text-left justify-start!"
          onClick={() => { dialog.current?.close(); editar(r); }}><LinhaFixa regra={r} /></button>)}
      </section>)}
    </dialog>
  </>;
}
