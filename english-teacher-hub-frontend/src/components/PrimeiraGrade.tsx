import { CalendarDays, Settings2 } from "lucide-react";
import { useState } from "react";
import { useSaida } from "@/hooks/useSaida";
import { domingo } from "@/lib/datas";
import { enviar } from "@/services/agenda";
import { ErroApi, mensagem } from "@/services/api";
import type { Grade } from "@/types/agenda";
import { Disponibilidade, proposta } from "./Disponibilidade";
import { Modal } from "./Modal";

export function PrimeiraGrade({ hoje, revisao }: { hoje: string; revisao: number }) {
  const atual = domingo(hoje);
  const [rascunho, editar] = useState<Grade>();
  const [salvando, ocupar] = useState(false);
  const [erro, informar] = useState<unknown>();
  const { saindo, fechar } = useSaida(() => { editar(undefined); informar(undefined); });

  async function salvar(grade: Grade) {
    if (salvando || saindo) return;
    ocupar(true);
    informar(undefined);
    try {
      await enviar({ rota: "grades", dados: grade }, revisao);
      window.location.replace("/agenda");
    } catch (e) {
      informar(e);
      ocupar(false);
    }
  }

  const aviso = erro !== undefined && <div role="alert">{mensagem(erro)}
    {erro instanceof ErroApi && erro.status === 409 &&
      <a className="block" href="/agenda">Recarregar agenda</a>}
  </div>;
  return <section className="lista mx-auto max-w-2xl p-5 sm:p-9 space-y-5">
    <div>
      <p className="sobretitulo">Primeiros passos</p>
      <h1 className="leading-tight mt-2">Configure sua disponibilidade</h1>
      <p className="muted mt-2">Escolha quando você pode dar aulas. Nenhum horário ficará disponível até você salvar a grade.</p>
    </div>
    <div className="rounded-xl bg-emerald-50 p-4 space-y-2">
      <h2 className="flex items-center gap-2"><CalendarDays aria-hidden />Grade sugerida</h2>
      <p><strong>Segunda a sexta</strong> das 07:00 às 21:00</p>
      <p>Intervalo das 11:00 às 12:30</p>
      <p>Sábado e domingo bloqueados</p>
    </div>
    <p className="muted">Horário de Brasília. Você pode ajustar a grade depois em Agenda → Disponibilidade.</p>
    {!rascunho && aviso}
    <div className="acoes">
      <button className="primario" disabled={salvando} onClick={() => salvar(proposta(atual))}>Usar grade sugerida</button>
      <button className="neutro" disabled={salvando} onClick={() => { informar(undefined); editar(proposta(atual)); }}>
        <Settings2 />Personalizar grade
      </button>
    </div>
    {rascunho && <Modal tituloId="personalizar" saindo={saindo} onClose={() => { if (!salvando) fechar(); }}>
      <form className="editor" onSubmit={e => { e.preventDefault(); void salvar(rascunho); }}>
        <h2 id="personalizar">Personalizar grade</h2>
        <fieldset className="editor" disabled={salvando}>
          <Disponibilidade grade={rascunho} mudar={editar} atual={atual} grades={[]} />
          {aviso}
          <div className="acoes justify-end">
            <button type="button" className="neutro" onClick={fechar}>Cancelar</button>
            <button className="primario">Salvar grade</button>
          </div>
        </fieldset>
      </form>
    </Modal>}
  </section>;
}
