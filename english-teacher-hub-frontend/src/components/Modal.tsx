"use client";

import { useLayoutEffect, useRef, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { useBodyScrollLock } from "@/hooks/useBodyScrollLock";

type Props = {
  children: ReactNode;
  tituloId: string;
  descricaoId?: string;
  className?: string;
  saindo: boolean;
  onClose: () => void;
};

export function Modal({ children, tituloId, descricaoId, className, saindo, onClose }: Props) {
  const janela = useRef<HTMLDialogElement>(null);
  const iniciouFora = useRef(false);
  useBodyScrollLock();

  useLayoutEffect(() => {
    const el = janela.current!;
    const origem = document.activeElement;
    el.showModal();
    if (document.activeElement === origem) el.querySelector<HTMLElement>("button:not(:disabled), input")?.focus();
    return () => {
      el.close();
      if (origem instanceof HTMLElement && origem.isConnected) origem.focus({ preventScroll: true });
    };
  }, []);

  function fora(e: React.MouseEvent<HTMLDialogElement>) {
    if (e.target !== e.currentTarget) return false;
    const r = e.currentTarget.getBoundingClientRect();
    return e.clientX < r.left || e.clientX >= r.right || e.clientY < r.top || e.clientY >= r.bottom;
  }

  if (typeof document === "undefined") return null;
  return createPortal(
    <dialog ref={janela} role="dialog" aria-modal="true" aria-labelledby={tituloId} aria-describedby={descricaoId}
      className={className} data-saindo={saindo} inert={saindo}
      onKeyDown={e => {
        if (e.key !== "Escape" || e.defaultPrevented) return;
        if (window.CSS?.supports?.("selector(:open)") && e.currentTarget.querySelector("select:open")) return;
        e.preventDefault();
        e.stopPropagation();
        if (!saindo) onClose();
      }}
      onCancel={e => { e.preventDefault(); if (!saindo) onClose(); }}
      onPointerDown={e => { iniciouFora.current = fora(e); }}
      onClick={e => { if (iniciouFora.current && fora(e) && !saindo) onClose(); }}>
      {children}
    </dialog>, document.body);
}

export function Drawer(props: Props) {
  return <Modal {...props} className="painel-aula" />;
}
