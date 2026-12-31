import { Settings } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useSaida } from "@/hooks/useSaida";
import type { Identidade } from "@/lib/sessao";
import type { Suporte } from "@/lib/suporte.server";
import { Modal } from "./Modal";
import { FormularioSenha } from "./Senha";
import { Contato } from "./Contato";

type Props = { conta: Identidade; suporte?: Suporte; anunciar: (texto: string) => void };

export function Configuracoes({ conta, suporte, anunciar }: Props) {
  const professor = conta.papel === "PROFESSOR";
  const titulo = professor ? "Configurações e suporte" : "Configurações";
  const [aberto, abrir] = useState<"menu" | "senha" | "suporte" | null>(null);
  const { saindo, fechar } = useSaida(() => abrir(null));
  const grupo = useRef<HTMLDivElement>(null);
  const botao = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (aberto !== "menu") return;
    grupo.current?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus();
    function fora(e: Event) {
      if (!grupo.current?.contains(e.target as Node)) abrir(atual => atual === "menu" ? null : atual);
    }
    document.addEventListener("pointerdown", fora);
    document.addEventListener("focusin", fora);
    return () => {
      document.removeEventListener("pointerdown", fora);
      document.removeEventListener("focusin", fora);
    };
  }, [aberto]);

  function escolher(acao: "senha" | "suporte" | null) {
    botao.current?.focus({ preventScroll: true });
    abrir(acao);
  }

  return <>
    <div ref={grupo} className="relative">
      <button ref={botao} className="icone" aria-label={titulo} title={titulo} aria-haspopup="menu"
        aria-expanded={aberto === "menu"} onClick={() => abrir(aberto === "menu" ? null : "menu")}
        onKeyDown={e => { if (e.key === "ArrowDown") { e.preventDefault(); abrir("menu"); } }}>
        <Settings aria-hidden />
      </button>
      {aberto === "menu" && <div className="menu-conta" role="menu" aria-label={titulo} onKeyDown={e => {
        if (e.key === "Escape") return escolher(null);
        if (e.key !== "ArrowDown" && e.key !== "ArrowUp") return;
        e.preventDefault();
        const itens = Array.from(e.currentTarget.querySelectorAll("button"));
        const atual = itens.indexOf(document.activeElement as HTMLButtonElement);
        itens[(atual + (e.key === "ArrowDown" ? 1 : -1) + itens.length) % itens.length].focus();
      }}>
        <button role="menuitem" tabIndex={-1} onClick={() => escolher("senha")}>Alterar senha</button>
        {professor && <button role="menuitem" tabIndex={-1} onClick={() => escolher("suporte")}>Suporte e contato</button>}
      </div>}
    </div>
    {aberto === "senha" && <Modal tituloId="troca" saindo={saindo} onClose={fechar}>
      <h2 id="troca">Alterar senha</h2>
      <FormularioSenha cancelar={fechar} concluir={() => { fechar(); anunciar("Senha alterada com sucesso."); }} />
    </Modal>}
    {professor && aberto === "suporte" && <Modal tituloId="suporte" saindo={saindo} onClose={fechar}>
      <Contato conta={conta} suporte={suporte} fechar={fechar} />
    </Modal>}
  </>;
}
