"use client";

import { useToast } from "@/components/Toast";
import { HorariosFixos } from "@/components/HorariosFixos";
import { useState } from "react";
import { Plus, Settings2 } from "lucide-react";
import { SeletorSemana } from "@/components/SeletorSemana";
import { CopiarLivres } from "@/components/CopiarLivres";
import { EditorAgenda } from "@/components/EditorAgenda";
import { QuadroSemana } from "@/components/Semana";
import { proposta } from "@/components/Disponibilidade";
import { useAgenda } from "@/hooks/useAgenda";
import { brasileira, deslocar, domingo, hojeSP, umaHora } from "@/lib/datas";
import type { Operacao } from "@/types/agenda";

export function Agenda({ dataInicial, referencia, nova, modo }: {
  dataInicial?: string; referencia?: string; nova?: boolean; modo?: "registrar" | "planejar";
}) {
  const { painel, erro, lendo, atualizar } = useAgenda(dataInicial);
  const [op, abrir] = useState<Operacao>();
  const { toast, anunciar } = useToast();
  const [atalho, definirAtalho] = useState(nova ? "nova" : referencia);
  const falha = erro && <div role="alert">{erro} <button className="neutro"
    onClick={() => atualizar(painel?.semana.inicio ?? domingo(hojeSP()))}>Atualizar agenda</button></div>;
  if (!painel) return falha || <p role="status">Carregando agenda…</p>;
  const { semana, grades } = painel;
  const { hoje, inicio, grade } = semana;
  const criar: Operacao = { tipo: "nova", fixa: false, data: hoje,
    horario: umaHora(grades.filter(g => g.vigenteDesde <= hoje).at(-1)?.inicio ?? "07:00") };
  const selecionada = atalho && atalho !== "nova" && semana.dias.flatMap(d => d.blocos).find(b => b.sessao?.ref === atalho)?.sessao;
  const editor: Operacao | undefined = op ?? (selecionada
    ? { tipo: "aula", aula: selecionada, modo } : atalho === "nova" && grade ? criar : undefined);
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
        {grade && <button className="primario" onClick={() => abrir(criar)}><Plus />Nova aula</button>}
      </div>
    </div>
    {falha}
    {toast}
    {atalho && atalho !== "nova" && !selecionada && <p role="alert">A aula não está mais disponível nesta semana.</p>}
    {!grades.length ? <div className="lista vazio">
      <h2>Configure sua primeira semana</h2>
      <p>Segunda a sexta, das 07:00 às 21:00, com intervalo das 11:00 às 12:30.<br />
        Sábado e domingo começam bloqueados. Ajuste a proposta antes de salvar.</p>
      <button className="primario" onClick={() => abrir({ tipo: "grade", grade: proposta(atual) })}>Configurar grade</button>
    </div> : <>
      <div className="acoes justify-between">
        <SeletorSemana inicio={inicio} hoje={hoje} navegar={navegar} />
        <CopiarLivres key={inicio + semana.revisao} inicio={inicio} />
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
