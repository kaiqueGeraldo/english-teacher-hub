"use client";

import { useState } from "react";
import { ChevronLeft, ChevronRight, Plus, Settings2 } from "lucide-react";
import { CopiarLivres } from "@/components/CopiarLivres";
import { EditorAgenda } from "@/components/EditorAgenda";
import { QuadroSemana } from "@/components/Semana";
import { proposta } from "@/components/Disponibilidade";
import { useAgenda } from "@/hooks/useAgenda";
import { brasileira, deslocar, dias, domingo, hojeSP, horas, indice } from "@/lib/datas";
import type { Operacao } from "@/types/agenda";

export function Agenda() {
  const { painel, erro, lendo, atualizar } = useAgenda();
  const [op, abrir] = useState<Operacao>();
  const [aviso, avisar] = useState("");
  const falha = erro && <div role="alert">{erro} <button className="neutro"
    onClick={() => atualizar(painel?.semana.inicio ?? domingo(hojeSP()))}>Atualizar agenda</button></div>;
  if (!painel) return falha || <p role="status">Carregando agenda…</p>;
  const { semana, grades, regras, alunos } = painel;
  const { hoje, inicio, grade } = semana;
  const atual = domingo(hoje);
  const futuras = grades.filter(g => g.vigenteDesde > hoje);
  let vigencia = inicio > atual ? inicio : deslocar(atual, 7);
  for (const futura of futuras) {
    if (futura.vigenteDesde === vigencia) vigencia = deslocar(vigencia, 7);
  }
  const modelo = grade ?? grades[0] ?? proposta(atual);
  function navegar(data: string) {
    avisar("");
    void atualizar(data);
  }
  function fechar(data?: string) {
    abrir(undefined);
    if (data) {
      avisar("Alteração salva.");
      void atualizar(domingo(data));
    }
  }
  return <section className="agenda">
    <div className="acoes justify-between">
      <div><span className="sobretitulo">Semana · São Paulo</span><h1>Agenda</h1></div>
      <div className="acoes">
        {grades.length > 0 && <button className="neutro" onClick={() => abrir({ tipo: "grade",
          grade: { ...modelo, id: undefined, vigenteDesde: vigencia },
        })}><Settings2 />Nova disponibilidade</button>}
        {grade && <button className="primario" onClick={() => abrir({ tipo: "nova", fixa: false,
          data: inicio === atual ? hoje : inicio,
          horario: { inicio: grade.inicio, fim: horas[indice(grade.inicio) + 1] },
        })}><Plus />Nova aula</button>}
      </div>
    </div>
    {falha}
    {aviso && <p className="sucesso" role="status">{aviso}</p>}
    {!grades.length ? <div className="lista vazio">
      <h2>Configure sua primeira semana</h2>
      <p>Segunda a sexta, das 07:00 às 21:00, com intervalo das 11:00 às 12:30.<br />
        Sábado e domingo começam bloqueados. Ajuste a proposta antes de salvar.</p>
      <button className="primario" onClick={() => abrir({ tipo: "grade", grade: proposta(atual) })}>Configurar grade</button>
    </div> : <>
      <div className="acoes justify-between">
        <h2 aria-live="polite">{brasileira(inicio)} a {brasileira(deslocar(inicio, 6))}</h2>
        <div className="acoes">
          <button className="neutro" aria-label="Semana anterior" onClick={() => navegar(deslocar(inicio, -7))}><ChevronLeft /></button>
          <button className="neutro" onClick={() => navegar(domingo(hojeSP()))}>Hoje</button>
          <button className="neutro" aria-label="Próxima semana" onClick={() => navegar(deslocar(inicio, 7))}><ChevronRight /></button>
        </div>
      </div>
      <div className="acoes">
        <details><summary>Horários fixos</summary>
          {regras.filter(r => !r.ateExclusivo || r.ateExclusivo > hoje).map(r =>
            <button className="neutro" key={r.id} onClick={() => abrir({ tipo: "regra", regra: r })}>
              {alunos.find(a => a.id === r.alunoId)?.nome} · {dias[r.diaSemana % 7]} · {r.inicio} – {r.fim}
              · desde {brasileira(r.desde)}{r.ateExclusivo && " até " + brasileira(deslocar(r.ateExclusivo, -1))}
            </button>)}
          <p className="muted">Para criar um fixo, selecione Nova aula e Toda semana.</p>
        </details>
        {futuras.length > 0 && <details><summary>Editar grades futuras</summary>
          {futuras.map(g => <button key={g.id} className="neutro" onClick={() => abrir({ tipo: "grade", grade: g })}>
            Desde {brasileira(g.vigenteDesde)} · {g.inicio} – {g.fim}</button>)}
        </details>}
      </div>
      <CopiarLivres key={inicio + semana.revisao} inicio={inicio} />
      {lendo && <p role="status">Atualizando semana…</p>}
      {!grade && <p>Nenhuma grade vigente nesta semana.</p>}
      <QuadroSemana semana={semana} abrir={abrir} />
    </>}
    {op && <EditorAgenda painel={painel} op={op} fechar={fechar} atualizar={() => atualizar(inicio)} />}
  </section>;
}
