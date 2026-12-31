import { useEffect, useId, useRef, useState } from "react";
import { Ellipsis } from "lucide-react";
import type { Usuario } from "@/services/usuarios";

type Props = {
  usuario: Usuario; proprio: boolean; ocupado: boolean;
  editar: () => void; pagar: () => void; desfazer: () => void; redefinir: () => void; alternar: () => void;
};

export function AcoesUsuario({ usuario, proprio, ocupado, editar, pagar, desfazer, redefinir, alternar }: Props) {
  const [aberto, mostrar] = useState(false);
  const [acima, inverter] = useState(false);
  const grupo = useRef<HTMLDivElement>(null);
  const botao = useRef<HTMLButtonElement>(null);
  const id = useId();
  const professor = usuario.papel === "PROFESSOR";

  useEffect(() => {
    if (!aberto) return;
    function fora(e: Event) {
      if (!grupo.current?.contains(e.target as Node)) mostrar(false);
    }
    document.addEventListener("pointerdown", fora);
    document.addEventListener("focusin", fora);
    return () => {
      document.removeEventListener("pointerdown", fora);
      document.removeEventListener("focusin", fora);
    };
  }, [aberto]);

  function fechar(acao?: () => void) {
    mostrar(false);
    botao.current?.focus();
    acao?.();
  }

  return <div className="acoes-conta">
    {professor && <button className="neutro" disabled={ocupado} onClick={editar}>Assinatura</button>}
    <div className="relative" ref={grupo} onKeyDown={e => { if (e.key === "Escape") fechar(); }}>
      <button ref={botao} className="neutro" aria-expanded={aberto} aria-controls={aberto ? id : undefined}
        aria-label={"Ações de " + usuario.nome} onClick={e => {
          const pos = e.currentTarget.getBoundingClientRect();
          const altura = usuario.pagamentoId ? 260 : 208;
          inverter(window.innerHeight - pos.bottom < altura && pos.top > altura);
          mostrar(!aberto);
        }}><Ellipsis aria-hidden /></button>
      {aberto && <div id={id} role="group" aria-label="Opções da conta" className={"menu-conta" + (acima ? " acima" : "")}>
        {professor && <>
          <button disabled={ocupado} onClick={() => fechar(editar)}>Editar assinatura</button>
          <button disabled={ocupado || usuario.plano === "ISENTO"} onClick={() => fechar(pagar)}>Registrar pagamento</button>
          {usuario.pagamentoId && <button disabled={ocupado} onClick={() => fechar(desfazer)}>Desfazer pagamento</button>}
        </>}
        <button disabled={ocupado} onClick={() => fechar(redefinir)}>Redefinir senha</button>
        <hr />
        <button className={usuario.ativo ? "excluir" : "text-emerald-800"} disabled={ocupado || proprio}
          aria-describedby={proprio ? id + "-aviso" : undefined}
          onClick={() => fechar(alternar)}>{usuario.ativo ? "Desativar" : "Ativar"}</button>
        {proprio && <small className="block px-3 pb-2" id={id + "-aviso"}>Você não pode desativar sua própria conta.</small>}
      </div>}
    </div>
  </div>;
}
