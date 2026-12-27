import { useConfirm } from "./ConfirmModalProvider";
import { useState } from "react";
import { brasileira, deslocar, dias, horas, indice, umaHora } from "@/lib/datas";
import type { Faixa, Grade, Horario, Tipo } from "@/types/agenda";

export function proposta(vigenteDesde: string): Grade {
  const faixas = [1, 2, 3, 4, 5].flatMap((diaSemana): Faixa[] => [
    { diaSemana, inicio: "07:00", fim: "11:00", tipo: "LIVRE" },
    { diaSemana, inicio: "11:00", fim: "12:30", tipo: "INTERVALO" },
    { diaSemana, inicio: "12:30", fim: "21:00", tipo: "LIVRE" },
  ]);
  return { vigenteDesde, inicio: "07:00", fim: "21:00", faixas };
}

export function Horas({ valor, mudar, aula = false, minimo = "00:00", maximo = "23:30" }: {
  minimo?: string; maximo?: string; aula?: boolean; valor: Horario; mudar: (v: Horario) => void }) {
  return <div className="par">
    {(["inicio", "fim"] as const).map(campo => <label key={campo}>{campo === "inicio" ? "Início" : "Fim"}
      <select value={valor[campo]} onChange={e => mudar(aula && campo === "inicio" ? umaHora(e.target.value) : { inicio: valor.inicio, fim: valor.fim, [campo]: e.target.value })}>
        {horas.map(h => <option key={h} disabled={campo === "inicio"
          ? h < minimo || h >= (aula ? "23:30" : valor.fim)
          : h <= valor.inicio || h > maximo}>{h}</option>)}
      </select>
    </label>)}
  </div>;
}

export function Disponibilidade({ grade, mudar, grades, atual, excluir, desatualizada }: {
  grade: Grade; mudar: (v: Grade) => void; grades: Grade[]; atual: string;
  excluir?: (id: string) => void; desatualizada?: boolean;
}) {
  const [rascunho, guardar] = useState(grade);
  const confirmar = useConfirm();
  const futuras = grades.filter(g => g.vigenteDesde > atual);
  const minimo = deslocar(atual, 7);
  let sugestao = minimo;
  for (const futura of futuras) {
    if (futura.vigenteDesde === sugestao) sugestao = deslocar(sugestao, 7);
  }
  const [dia, setDia] = useState(1);
  const doDia = (d: number) => grade.faixas.filter(f => f.diaSemana === d)
    .sort((a, b) => a.inicio.localeCompare(b.inicio));
  const segunda = doDia(1);
  const iguais = [2, 3, 4, 5].every(d => {
    const lista = doDia(d);
    return lista.length === segunda.length && lista.every((f, i) =>
      f.inicio === segunda[i].inicio && f.fim === segunda[i].fim && f.tipo === segunda[i].tipo);
  });
  const faixas = doDia(dia);
  const lacuna = [grade.inicio, ...faixas.map(f => f.fim)]
    .map((inicio, i) => ({ inicio, fim: faixas[i]?.inicio ?? grade.fim }))
    .find(h => h.inicio < h.fim);
  const outras = grade.faixas.filter(f => f.diaSemana !== dia);
  const trocar = (lista: Faixa[]) => mudar({ ...grade, faixas: [...outras, ...lista] });
  function atualizar(i: number, dados: Partial<Faixa>) {
    const atual = faixas[i];
    const nova = { ...atual, ...dados };
    const lista = [...faixas];
    lista[i] = nova;
    if (lista[i - 1]?.fim === atual.inicio) lista[i - 1] = { ...lista[i - 1], fim: nova.inicio };
    if (lista[i + 1]?.inicio === atual.fim) lista[i + 1] = { ...lista[i + 1], inicio: nova.fim };
    if (lista.every((f, j) => f.inicio < f.fim && (!j || lista[j - 1].fim <= f.inicio))) trocar(lista);
  }
  return <>
    {grade.id ? <div className="acoes justify-between">
      <strong>A partir de {brasileira(grade.vigenteDesde)}</strong>
      <button className="neutro" type="button" onClick={() => mudar(rascunho)}>Voltar à atual</button>
    </div> : grades.length > 0 && <div className="acoes">
      <label className="flex items-center"><input type="checkbox" checked={grade.vigenteDesde !== atual}
        onChange={e => mudar({ ...grade, vigenteDesde: e.target.checked ? sugestao : atual })} />
        Aplicar a partir de…</label>
      {grade.vigenteDesde === atual ? <span className="muted">Vale desde o domingo atual</span> :
        <label>Domingo de início<input type="date" required min={minimo} step={7} value={grade.vigenteDesde}
          onChange={e => mudar({ ...grade, vigenteDesde: e.target.value })} /></label>}
    </div>}
    <p>Limites diários</p>
    <Horas valor={grade} mudar={h => mudar({ ...grade, ...h })} />
    <label>Dia da semana<select value={dia} onChange={e => setDia(Number(e.target.value))}>
      {dias.map((d, i) => <option key={d} value={i || 7}>{d}</option>)}
    </select></label>
    <p className="muted">Horários sem faixa ficam bloqueados. Revise cada dia antes de salvar.</p>
    {faixas.map((f, i) => <div className="trecho" key={i}>
      <Horas valor={f} mudar={h => atualizar(i, h)}
        minimo={faixas[i - 1]?.fim === f.inicio ? horas[indice(faixas[i - 1].inicio) + 1] : faixas[i - 1]?.fim ?? grade.inicio}
        maximo={faixas[i + 1]?.inicio === f.fim ? horas[indice(faixas[i + 1].fim) - 1] : faixas[i + 1]?.inicio ?? grade.fim} />
      <label>Estado<select value={f.tipo} onChange={e => atualizar(i, { tipo: e.target.value as Tipo })}>
        <option value="LIVRE">Livre</option><option value="INTERVALO">Intervalo</option>
        <option value="BLOQUEADO">Bloqueado</option>
      </select></label>
      <button type="button" className="neutro" onClick={() => trocar(faixas.filter((_, j) => i !== j))}>Remover</button>
    </div>)}
    <div className="acoes">
      <button className="neutro" type="button" disabled={!lacuna} onClick={() => lacuna && trocar([...faixas, {
        diaSemana: dia, tipo: "LIVRE", ...lacuna,
      }])}>Adicionar faixa</button>
      <button type="button" aria-pressed={iguais} className={iguais ? "primario" : "neutro"} onClick={() => mudar({ ...grade,
        faixas: [...grade.faixas.filter(f => f.diaSemana > 5), ...[1,2,3,4,5].flatMap(diaSemana =>
          faixas.map(f => ({ ...f, diaSemana })))],
      })}>Aplicar este dia de segunda a sexta</button>
    </div>
    {excluir && !grade.id && futuras.length > 0 && <section className="border-t border-(--line) pt-3 space-y-2">
      <h3 className="font-semibold">Disponibilidades agendadas</h3>
      {futuras.map(f => <div className="acoes justify-between" key={f.id}>
        <span className="muted">{brasileira(f.vigenteDesde)} · {f.inicio} – {f.fim}</span>
        <div className="acoes">
          <button type="button" className="neutro" onClick={() => {
            guardar(grade);
            mudar(f);
          }}>Editar</button>
          <button type="button" className="neutro excluir" disabled={desatualizada}
            onClick={async () => {
              if (await confirmar({
                title: "Excluir grade de " + brasileira(f.vigenteDesde) + "?",
                description: "A disponibilidade anterior voltará a valer. Alterações não salvas serão descartadas.",
                confirmLabel: "Confirmar exclusão", variant: "danger",
              })) excluir(f.id!);
            }}>Excluir</button>
        </div>
      </div>)}
    </section>}
  </>;
}
