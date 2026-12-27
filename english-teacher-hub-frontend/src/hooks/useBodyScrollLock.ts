import { useLayoutEffect } from "react";

let ativos = 0;
let restaurar: () => void;

function bloquear() {
  const { body, documentElement: raiz } = document;
  const { overflow, paddingRight } = body.style;
  const anterior = raiz.style.overflow;
  if (!window.CSS?.supports?.("scrollbar-gutter", "stable")) {
    const largura = window.innerWidth - raiz.clientWidth;
    if (largura > 0 && raiz.clientWidth) {
      body.style.paddingRight = (parseFloat(getComputedStyle(body).paddingRight) || 0) + largura + "px";
    }
  }
  raiz.style.overflow = body.style.overflow = "hidden";
  return () => {
    raiz.style.overflow = anterior;
    body.style.overflow = overflow;
    body.style.paddingRight = paddingRight;
  };
}

export function useBodyScrollLock() {
  useLayoutEffect(() => {
    if (ativos++ === 0) restaurar = bloquear();
    return () => {
      if (--ativos === 0) restaurar();
    };
  }, []);
}
