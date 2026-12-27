import { useEffect, useRef, useState } from "react";
import { Copy, Share2, X } from "lucide-react";
import { brasileira, deslocar, dias, diaISO } from "@/lib/datas";
import { livres } from "@/services/agenda";
import { mensagem } from "@/services/api";
import type { Livres } from "@/types/agenda";

export function CopiarLivres({ inicio }: { inicio: string }) {
  const [semana, mostrar] = useState<string>();
  return <>
    <button className="neutro" onClick={() => mostrar(inicio)}><Share2 />Horários livres</button>
    {semana && <Previa inicio={semana} mostrar={mostrar} />}
  </>;
}

function Previa({ inicio, mostrar }: { inicio: string; mostrar: (data?: string) => void }) {
  const janela = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const el = janela.current!;
    el.showModal();
    return () => el.close();
  }, []);
  return <dialog className="compartilhar" ref={janela} aria-labelledby="compartilhar" onCancel={() => mostrar()}>
    <div className="acoes justify-between">
      <h2 id="compartilhar">Compartilhar horários livres</h2>
      <button className="icone" aria-label="Fechar" onClick={() => mostrar()}><X /></button>
    </div>
    <p className="muted my-3">Horário de Brasília · Apenas vagas que ainda não começaram.</p>
    <Mensagem key={inicio} inicio={inicio} proxima={() => mostrar(deslocar(inicio, 7))} />
  </dialog>;
}

function Mensagem({ inicio, proxima }: { inicio: string; proxima: () => void }) {
  const [dados, definir] = useState<Livres>();
  const [erro, falhar] = useState("");
  const [copia, avisar] = useState<"manual" | "copiada">();
  const aviso = copia === "manual" ? "Selecione o texto e copie manualmente." : copia ? "Horários copiados." : "";
  const [editar, alternar] = useState(false);
  const [rascunho, escrever] = useState<string>();
  const texto = rascunho ?? dados?.texto ?? "";
  const campo = useRef<HTMLTextAreaElement>(null);
  useEffect(() => {
    if (editar && copia === "manual") {
      campo.current?.focus();
      campo.current?.select();
    }
  }, [editar, copia]);
  useEffect(() => {
    const controle = new AbortController();
    livres(inicio, controle.signal).then(definir).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [inicio]);

  async function copiar() {
    try {
      await navigator.clipboard.writeText(texto);
      avisar("copiada");
    } catch {
      alternar(true);
      avisar("manual");
    }
  }

  return <>
    <h3 className="font-semibold" aria-live="polite">{brasileira(inicio)} – {brasileira(deslocar(inicio, 6))}</h3>
    <div className="acoes my-3">
      <button className="chip" aria-pressed={!editar} onClick={() => alternar(false)}>Resumo visual</button>
      <button className="chip" disabled={!dados} aria-pressed={editar} onClick={() => alternar(true)}>Editar texto</button>
    </div>
    <div className="corpo-previa">
      {erro ? <p role="alert">{erro}</p> : !dados ? <p role="status">Consultando horários…</p> :
        editar ? <textarea aria-label="Texto para copiar" ref={campo} rows={10} value={texto}
          onChange={e => { escrever(e.target.value); avisar(undefined); }} /> :
        !dados.dias.length ? <p className="cartao">Não há mais horários livres nesta semana.</p> :
        <ul className="divide-y divide-(--line)">
          {dados.dias.map(d => <li key={d.data} className="vagas">
            <strong>{dias[diaISO(d.data) % 7]} <span className="muted">{brasileira(d.data).slice(0, 5)}</span></strong>
            <div className="acoes">{d.faixas.map(f =>
              <span className="chip" key={f.inicio}>{f.inicio} às {f.fim}</span>)}</div>
          </li>)}
        </ul>}
    </div>
    {dados && !dados.dias.length && <button className="neutro mt-3" onClick={proxima}>Ver próxima semana →</button>}
    <footer className="acoes justify-between pt-3 border-t border-(--line)">
      <span role="status" className="muted">{aviso || (rascunho !== undefined && "Texto editado")}</span>
      <button className="primario" disabled={!dados?.dias.length || !texto.trim()} onClick={copiar}>
        <Copy />Copiar para WhatsApp</button>
    </footer>
  </>;
}
