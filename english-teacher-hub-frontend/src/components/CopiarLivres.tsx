import { useEffect, useRef, useState } from "react";
import { Copy, Share2, X } from "lucide-react";
import { brasileira, deslocar, domingo, hojeSP } from "@/lib/datas";
import { livres } from "@/services/agenda";
import { mensagem } from "@/services/api";
import type { Livres } from "@/types/agenda";

export function CopiarLivres({ inicio }: { inicio: string }) {
  const [semana, mostrar] = useState<string>();
  return <>
    <button className="neutro" onClick={() => mostrar(inicio)}><Share2 />Compartilhar horários livres</button>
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
  return <dialog ref={janela} aria-labelledby="compartilhar" onCancel={() => mostrar()}>
    <div className="acoes justify-between">
      <h2 id="compartilhar">Compartilhar horários livres</h2>
      <button className="icone" aria-label="Fechar" onClick={() => mostrar()}><X /></button>
    </div>
    <p className="muted my-3">Texto pronto para enviar no WhatsApp. Horários passados e nomes de alunos ficam de fora.</p>
    <Mensagem key={inicio} inicio={inicio} proxima={() => mostrar(deslocar(inicio, 7))} />
  </dialog>;
}

function Mensagem({ inicio, proxima }: { inicio: string; proxima: () => void }) {
  const [dados, definir] = useState<Livres>();
  const [erro, falhar] = useState("");
  const [aviso, avisar] = useState("");
  const campo = useRef<HTMLTextAreaElement>(null);
  useEffect(() => {
    const controle = new AbortController();
    livres(inicio, controle.signal).then(definir).catch(e => {
      if (!controle.signal.aborted) falhar(mensagem(e));
    });
    return () => controle.abort();
  }, [inicio]);

  async function copiar(texto: string) {
    try {
      await navigator.clipboard.writeText(texto);
      avisar("Horários copiados.");
    } catch {
      campo.current?.focus();
      campo.current?.select();
      avisar("Selecione o texto e copie manualmente.");
    }
  }

  return <div className="space-y-3">
    <h3 className="font-semibold" aria-live="polite">{brasileira(inicio)} – {brasileira(deslocar(inicio, 6))}</h3>
    {erro ? <p role="alert">{erro}</p> : !dados ? <p role="status">Consultando horários…</p> :
      !dados.dias.length ? <>
        <p className="cartao">{inicio === domingo(hojeSP())
          ? "Não há mais horários livres restantes nesta semana (horários passados são ignorados)."
          : "Não há horários livres nessa semana."}</p>
        <button className="primario" onClick={proxima}>Ver próxima semana →</button>
      </> : <>
        <textarea aria-label="Texto para copiar" readOnly rows={8} value={dados.texto} />
        <div className="acoes justify-between">
          <span role="status">{aviso}</span>
          <button className="primario" onClick={() => copiar(dados.texto)}><Copy />Copiar texto</button>
        </div>
      </>}
  </div>;
}
