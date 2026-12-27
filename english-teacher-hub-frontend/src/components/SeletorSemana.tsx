import { usePresenca } from "@/hooks/usePresenca";
import { useEffect, useRef, useState } from "react";
import { CalendarDays, ChevronDown, ChevronLeft, ChevronRight } from "lucide-react";
import { brasileira, deslocar, dias, domingo } from "@/lib/datas";

const periodo = (inicio: string) => brasileira(inicio) + " – " + brasileira(deslocar(inicio, 6));
const formato = new Intl.DateTimeFormat("pt-BR", { month: "long", year: "numeric" });

export function SeletorSemana({ inicio, hoje, navegar }: {
  inicio: string; hoje: string; navegar: (data: string) => void;
}) {
  const [aberto, abrir] = useState(false);
  const { conteudo, saindo } = usePresenca(aberto || undefined);
  const [mes, mudar] = useState(inicio.slice(0, 7) + "-01");
  const raiz = useRef<HTMLDivElement>(null);
  const gatilho = useRef<HTMLButtonElement>(null);
  const atual = domingo(hoje);
  const primeiro = domingo(mes);
  const seguinte = deslocar(mes, 32).slice(0, 7) + "-01";
  const semanas = Array.from({ length: 6 }, (_, i) => deslocar(primeiro, i * 7)).filter(d => d < seguinte);

  useEffect(() => {
    if (!aberto) return;
    const el = raiz.current!;
    el.querySelector<HTMLButtonElement>('[aria-pressed="true"]')?.focus();
    function fora(e: Event) {
      if (!el.contains(e.target as Node)) abrir(false);
    }
    document.addEventListener("pointerdown", fora);
    document.addEventListener("focusin", fora);
    return () => {
      document.removeEventListener("pointerdown", fora);
      document.removeEventListener("focusin", fora);
    };
  }, [aberto]);

  function fechar(data?: string) {
    abrir(false);
    gatilho.current?.focus();
    if (data) navegar(data);
  }

  return <div className="periodo">
    <button className="neutro" aria-label="Semana anterior" onClick={() => navegar(deslocar(inicio, -7))}><ChevronLeft /></button>
    <div ref={raiz} onKeyDown={e => { if (e.key === "Escape") fechar(); }}>
      <button className="neutro intervalo" ref={gatilho} aria-expanded={aberto} aria-haspopup="dialog"
        onClick={() => { mudar(inicio.slice(0, 7) + "-01"); abrir(!aberto); }}>
        <CalendarDays /><span aria-live="polite">{periodo(inicio)}</span><ChevronDown />
      </button>
      {conteudo && <div data-saindo={saindo} inert={saindo} aria-hidden={saindo} className="seletor lista" role="dialog" aria-label="Escolher semana">
        <div className="acoes justify-between">
          <button className="icone" aria-label="Mês anterior" onClick={() => mudar(deslocar(mes, -1).slice(0, 7) + "-01")}><ChevronLeft /></button>
          <strong className="first-letter:uppercase" aria-live="polite">{formato.format(new Date(mes + "T12:00:00"))}</strong>
          <button className="icone" aria-label="Próximo mês" onClick={() => mudar(seguinte)}><ChevronRight /></button>
        </div>
        <div className="linha-mes muted" aria-hidden>{dias.map(d => <span key={d}>{d.slice(0, 3)}</span>)}</div>
        {semanas.map((d, i) => <button key={d} className="linha-mes" aria-pressed={d === inicio}
          aria-label={"Semana de " + periodo(d)} onClick={() => fechar(d)}
          onKeyDown={e => {
            const atalhos: Record<string, number> = { ArrowDown: i + 1, ArrowUp: i - 1, Home: 0, End: semanas.length - 1 };
            const destino = atalhos[e.key];
            if (destino === undefined) return;
            e.preventDefault();
            const linhas = raiz.current?.querySelectorAll<HTMLButtonElement>("button.linha-mes");
            linhas?.[Math.max(0, Math.min(destino, semanas.length - 1))].focus();
          }}>
          {dias.map((_, n) => {
            const data = deslocar(d, n);
            return <span key={data} aria-current={data === hoje ? "date" : undefined}
              className={data < mes || data >= seguinte ? "outro-mes" : ""}>{Number(data.slice(-2))}</span>;
          })}
        </button>)}
        <div className="atalhos">
          {["Esta semana", "Próxima semana", "Em 4 semanas"].map((rotulo, i) =>
            <button key={rotulo} onClick={() => fechar(deslocar(atual, [0, 7, 28][i]))}>{rotulo}</button>)}
        </div>
      </div>}
    </div>
    <button className="neutro" aria-label="Próxima semana" onClick={() => navegar(deslocar(inicio, 7))}><ChevronRight /></button>
    <button className="neutro" onClick={() => navegar(atual)}>Hoje</button>
  </div>;
}
