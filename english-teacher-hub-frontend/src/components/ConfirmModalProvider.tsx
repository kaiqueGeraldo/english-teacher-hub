"use client";

import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from "react";
import { useSaida } from "@/hooks/useSaida";
import { Modal } from "./Modal";

type Options = {
  title: string;
  description: ReactNode;
  confirmLabel?: string;
  cancelLabel?: string;
  variant?: "default" | "danger";
};
type Confirm = (options: Options) => Promise<boolean>;
const Contexto = createContext<Confirm | null>(null);

export function useConfirm() {
  const confirmar = useContext(Contexto);
  if (!confirmar) throw new Error("useConfirm requer ConfirmModalProvider");
  return confirmar;
}

export function ConfirmModalProvider({ children }: { children: ReactNode }) {
  const [opcoes, mostrar] = useState<Options>();
  const resolver = useRef<((aceito: boolean) => void) | null>(null);
  const confirmar = useCallback<Confirm>(options => new Promise(resolve => {
    if (resolver.current) return resolve(false);
    resolver.current = resolve;
    mostrar(options);
  }), []);

  useEffect(() => () => {
    resolver.current?.(false);
    resolver.current = null;
  }, []);

  const { saindo, fechar } = useSaida((aceito: boolean) => {
    mostrar(undefined);
    resolver.current?.(aceito);
    resolver.current = null;
  });

  return <Contexto.Provider value={confirmar}>
    {children}
    {opcoes && <Modal tituloId="confirmacao" descricaoId="motivo" className="confirmacao"
      saindo={saindo} onClose={() => fechar(false)}>
      <h2 id="confirmacao">{opcoes.title}</h2>
      <div id="motivo" className="my-4 space-y-3">{opcoes.description}</div>
      <footer className="acoes justify-end">
        <button className="neutro" onClick={() => fechar(false)}>{opcoes.cancelLabel ?? "Cancelar"}</button>
        <button className={opcoes.variant === "danger" ? "perigo" : "primario"}
          onClick={() => fechar(true)}>{opcoes.confirmLabel ?? "Confirmar"}</button>
      </footer>
    </Modal>}
  </Contexto.Provider>;
}
