import { useState } from "react";
import { livres } from "@/services/agenda";
import { mensagem } from "@/services/api";

export function CopiarLivres({ inicio }: { inicio: string }) {
  const [aviso, avisar] = useState("");
  const [manual, selecionar] = useState("");
  const [ocupado, ocupar] = useState(false);

  async function copiar() {
    ocupar(true);
    selecionar("");
    avisar("");
    try {
      const { dias, texto } = await livres(inicio);
      try {
        await navigator.clipboard.writeText(texto);
        avisar(dias.length ? "Horários copiados." : texto + " Mensagem copiada.");
      } catch {
        selecionar(texto);
        avisar((dias.length ? "" : texto + " ") + "Selecione o texto e copie manualmente.");
      }
    } catch (e) { avisar(mensagem(e)); }
    finally { ocupar(false); }
  }

  return <div>
    <button className="neutro" disabled={ocupado} onClick={copiar}>Copiar horários livres da semana</button>
    <p role="status">{aviso}</p>
    {manual && <label>Texto para copiar<textarea readOnly rows={6} value={manual}
      onFocus={e => e.target.select()} /></label>}
  </div>;
}
