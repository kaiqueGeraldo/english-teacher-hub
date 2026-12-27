import { useEffect, useState } from "react";

// Mantém o conteúdo anterior durante a saída e cancela o descarte se reabrir.
export function usePresenca<T>(valor: T | undefined) {
  const [anterior, guardar] = useState(valor);
  if (valor !== undefined && valor !== anterior) guardar(valor);
  const saindo = valor === undefined && anterior !== undefined;
  useEffect(() => {
    if (!saindo) return;
    const timer = window.setTimeout(() => guardar(undefined), 120);
    return () => window.clearTimeout(timer);
  }, [saindo]);
  const animar = saindo && window.matchMedia?.("(prefers-reduced-motion: no-preference)").matches;
  return { conteudo: animar ? anterior : valor, saindo };
}
