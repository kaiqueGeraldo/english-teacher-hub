import { useState } from "react";
import { CampoTexto } from "./CampoTexto";
import { brasileira } from "@/lib/datas";
import { categorias, rotulos, type Aula, type Detalhe, type Plano } from "@/types/agenda";

function linkMaterial(parte: string) {
  if (!/^https?:\/\//i.test(parte) || /[\p{Cc}<>"\\]|%0[ad]/iu.test(parte)) return false;
  const url = URL.parse(parte);
  return url && !url.username && !url.password;
}

export function Materiais({ texto }: { texto: string }) {
  return <span className="whitespace-pre-wrap">{texto.split(/(\s+)/).map((parte, i) =>
    linkMaterial(parte)
      ? <a key={i} className="underline" href={parte} rel="noopener noreferrer" target="_blank">{parte}</a>
      : parte)}</span>;
}

export function VerPlano({ plano }: { plano: Plano | null }) {
  if (!plano) return <p className="muted">Sem planejamento.</p>;
  return <div className="whitespace-pre-wrap">
    <p><strong>Tema</strong> · {plano.tema}</p>
    {plano.materiais && <p><strong>Materiais</strong> · <Materiais texto={plano.materiais} /></p>}
    {plano.tarefa && <p><strong>Tarefa</strong> · {plano.tarefa}</p>}
  </div>;
}

export function Origens({ aula }: { aula: Aula }) {
  if (!aula.remarcacoesCount) return null;
  return <details className="muted">
    <summary>↻ {aula.remarcacoesCount}× · Remarcada de {brasileira(aula.origens[0].data)} às {aula.origens[0].inicio}
      {aula.origens[0].motivo && <small className="block whitespace-pre-wrap wrap-anywhere">Motivo · {aula.origens[0].motivo}</small>}
    </summary>
    <ol>{aula.origens.map((o, i) => <li key={i}>{brasileira(o.data)} · {o.inicio} – {o.fim}
      {i > 0 && o.motivo && <small className="block whitespace-pre-wrap wrap-anywhere">Motivo · {o.motivo}</small>}
    </li>)}</ol>
  </details>;
}

export function Acompanhamento({ aula, modo }: { aula: Detalhe; modo: string }) {
  const { planejamento: plano, registro } = aula;
  const [ativas, definir] = useState(registro?.categorias ?? []);
  return <>
    {aula.status === "AGENDADA" && <fieldset hidden={modo !== "planejar"} disabled={modo !== "planejar"}>
      <div className="editor">
        <CampoTexto titulo="Tema" nome="tema" valor={plano?.tema} />
        <CampoTexto titulo="Materiais" nome="materiais" valor={plano?.materiais} />
        {plano?.materiais && <Materiais texto={plano.materiais} />}
        <CampoTexto titulo="Tarefa" nome="tarefa" valor={plano?.tarefa} />
      </div>
    </fieldset>}
    <fieldset hidden={modo !== "registrar"} disabled={modo !== "registrar"}>
      <div className="editor">
        <section className="cartao"><h3 className="sobretitulo">Planejamento</h3><VerPlano plano={plano} /></section>
        <CampoTexto titulo="Resumo" nome="resumo" valor={registro?.resumo} />
        <CampoTexto titulo="Avanços" nome="avancos" valor={registro?.avancos} />
        <CampoTexto titulo="Dificuldades" nome="dificuldades" valor={registro?.dificuldades} />
        <fieldset><legend>Categorias de dificuldade</legend>
          <div className="acoes mt-2">{categorias.map(c => <button key={c} type="button"
            className="chip" aria-pressed={ativas.includes(c)}
            onClick={() => definir(ativas.includes(c) ? ativas.filter(v => v !== c) : [...ativas, c])}>{rotulos[c]}</button>)}</div>
          {ativas.map(c => <input key={c} type="hidden" name="categorias" value={c} />)}
        </fieldset>
      </div>
    </fieldset>
  </>;
}
