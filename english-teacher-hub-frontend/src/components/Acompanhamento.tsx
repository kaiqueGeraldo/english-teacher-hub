import { categorias, type Detalhe, type Plano } from "@/types/agenda";

export function Materiais({ texto }: { texto: string }) {
  return <span className="whitespace-pre-wrap">{texto.split(/(\s+)/).map((parte, i) =>
    /^https?:\/\//i.test(parte) && URL.canParse(parte)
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

export function Acompanhamento({ aula, modo }: { aula: Detalhe; modo: string }) {
  const { planejamento: plano, registro } = aula;
  return <>
    {aula.status === "AGENDADA" && <fieldset hidden={modo !== "planejar"} disabled={modo !== "planejar"}>
      <div className="editor">
        <label>Tema<input name="tema" required defaultValue={plano?.tema} /></label>
        <label>Materiais<textarea name="materiais" defaultValue={plano?.materiais ?? ""} /></label>
        {plano?.materiais && <Materiais texto={plano.materiais} />}
        <label>Tarefa<textarea name="tarefa" defaultValue={plano?.tarefa ?? ""} /></label>
      </div>
    </fieldset>}
    <fieldset hidden={modo !== "registrar"} disabled={modo !== "registrar"}>
      <div className="editor">
        <VerPlano plano={plano} />
        <label>Resumo<textarea name="resumo" required defaultValue={registro?.resumo} /></label>
        <label>Avanços<textarea name="avancos" defaultValue={registro?.avancos ?? ""} /></label>
        <label>Dificuldades<textarea name="dificuldades" defaultValue={registro?.dificuldades ?? ""} /></label>
        <fieldset><legend>Categorias de dificuldade</legend>
          <div className="acoes">{categorias.map(c => <label key={c} className="flex items-center gap-1">
            <input type="checkbox" name="categorias" value={c} defaultChecked={registro?.categorias.includes(c)} />{c}
          </label>)}</div>
        </fieldset>
      </div>
    </fieldset>
  </>;
}
