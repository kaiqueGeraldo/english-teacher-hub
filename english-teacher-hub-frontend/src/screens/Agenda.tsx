"use client";

import { useToast } from "@/components/Toast";
import { HorariosFixos } from "@/components/HorariosFixos";
import { useState } from "react";
import { ChevronLeft, ChevronRight, Plus, Settings2 } from "lucide-react";
import { CopiarLivres } from "@/components/CopiarLivres";
import { EditorAgenda } from "@/components/EditorAgenda";
import { QuadroSemana } from "@/components/Semana";
import { proposta } from "@/components/Disponibilidade";
import { useAgenda } from "@/hooks/useAgenda";
import { brasileira, deslocar, domingo, hojeSP, umaHora } from "@/lib/datas";
import type { Operacao } from "@/types/agenda";

export function Agenda({ dataInicial, referencia }: { dataInicial?: string; referencia?: string }) {
  const { painel, erro, lendo, atualizar } = useAgenda(dataInicial);
  const [op, abrir] = useState<Operacao>();
  const { toast, anunciar } = useToast();
  const [atalho, definirAtalho] = useState(referencia);
  const falha = erro && <div role="alert">{erro} <button className="neutro"
    onClick={() => atualizar(painel?.semana.inicio ?? domingo(hojeSP()))}>Atualizar agenda</button></div>;
  if (!painel) return falha || <p role="status">Carregando agenda…</p>;
  const { semana, grades } = painel;
  const { hoje, inicio, grade } = semana;
  const selecionada = atalho && semana.dias.flatMap(d => d.blocos).find(b => b.sessao?.ref === atalho)?.sessao;
  const editor: Operacao | undefined = op ?? (selecionada ? { tipo: "aula", aula: selecionada } : undefined);
  const atual = domingo(hoje);
  const futuras = grades.filter(g => g.vigenteDesde > hoje);
  let vigencia = inicio > atual ? inicio : deslocar(atual, 7);
  for (const futura of futuras) {
    if (futura.vigenteDesde === vigencia) vigencia = deslocar(vigencia, 7);
  }
  const modelo = grade ?? grades[0] ?? proposta(atual);
  function navegar(data: string) {
    definirAtalho(undefined);
    anunciar();
    void atualizar(data);
  }
  function fechar(data?: string) {
    definirAtalho(undefined);
    abrir(undefined);
    if (data) {
      anunciar("Alteração salva.");
      void atualizar(domingo(data));
    }
  }
  return <section className="agenda">
    <div className="acoes justify-between">
      <div><span className="sobretitulo">Semana · São Paulo</span><h1>Agenda</h1></div>
      <div className="acoes">
        <HorariosFixos painel={painel} editar={regra => abrir({ tipo: "regra", regra })} />
        {grades.length > 0 && <button className="neutro" onClick={() => abrir({ tipo: "grade",
          grade: { ...modelo, id: undefined, vigenteDesde: vigencia },
        })}><Settings2 />Nova disponibilidade</button>}
        {grade && <button className="primario" onClick={() => abrir({ tipo: "nova", fixa: false,
          data: hojeSP(), horario: umaHora(grades.filter(g => g.vigenteDesde <= hoje).at(-1)?.inicio ?? grade.inicio),
        })}><Plus />Nova aula</button>}
      </div>
    </div>
    {falha}
    {toast}
    {atalho && !selecionada && <p role="alert">A aula não está mais disponível nesta semana.</p>}
    {!grades.length ? <div className="lista vazio">
      <h2>Configure sua primeira semana</h2>
      <p>Segunda a sexta, das 07:00 às 21:00, com intervalo das 11:00 às 12:30.<br />
        Sábado e domingo começam bloqueados. Ajuste a proposta antes de salvar.</p>
      <button className="primario" onClick={() => abrir({ tipo: "grade", grade: proposta(atual) })}>Configurar grade</button>
    </div> : <>
      <div className="acoes justify-between">
        <h2 aria-live="polite">{brasileira(inicio)} a {brasileira(deslocar(inicio, 6))}</h2>
        <div className="acoes">
          <CopiarLivres key={inicio + semana.revisao} inicio={inicio} />
          <input type="date" className="calendario" aria-label="Ir para a semana de" key={inicio}
            defaultValue={inicio} onChange={e => { if (e.target.value) navegar(domingo(e.target.value)); }} />
          <button className="neutro" aria-label="Semana anterior" onClick={() => navegar(deslocar(inicio, -7))}><ChevronLeft /></button>
          <button className="neutro" onClick={() => navegar(domingo(hojeSP()))}>Hoje</button>
          <button className="neutro" aria-label="Próxima semana" onClick={() => navegar(deslocar(inicio, 7))}><ChevronRight /></button>
        </div>
      </div>
      <div className="acoes">
        {futuras.length > 0 && <details><summary>Editar grades futuras</summary>
          {futuras.map(g => <button key={g.id} className="neutro" onClick={() => abrir({ tipo: "grade", grade: g })}>
            Desde {brasileira(g.vigenteDesde)} · {g.inicio} – {g.fim}</button>)}
        </details>}
      </div>
      {lendo && <p className="sr-only" role="status">Atualizando semana…</p>}
      {!grade && <p>Nenhuma grade vigente nesta semana.</p>}
      <QuadroSemana semana={semana} abrir={abrir} />
    </>}
    {editor && <EditorAgenda painel={painel} op={editor} fechar={fechar} atualizar={() => atualizar(inicio)} />}
  </section>;
}
