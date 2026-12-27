import { useLayoutEffect, useRef, useState } from "react";

export function useSaida<T extends unknown[]>(concluir: (...args: T) => void, duracao = 140) {
  const [saindo, mudar] = useState(false);
  const pendente = useRef<(() => void) | null>(null);

  useLayoutEffect(() => {
    if (!saindo) return;
    const timer = window.setTimeout(() => {
      pendente.current?.();
      pendente.current = null;
      mudar(false);
    }, duracao);
    return () => window.clearTimeout(timer);
  }, [saindo, duracao]);

  function fechar(...args: T) {
    if (pendente.current) return;
    if (!window.matchMedia?.("(prefers-reduced-motion: no-preference)").matches) {
      concluir(...args);
      return;
    }
    pendente.current = () => concluir(...args);
    mudar(true);
  }

  return { saindo, fechar };
}
