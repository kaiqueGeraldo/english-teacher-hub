import { usePresenca } from "@/hooks/usePresenca";
import { useCallback, useEffect, useState } from "react";

export function useToast() {
  const [aviso, definir] = useState<{ texto: string }>();
  useEffect(() => {
    if (!aviso) return;
    const timer = setTimeout(() => definir(undefined), 4000);
    return () => clearTimeout(timer);
  }, [aviso]);
  const anunciar = useCallback((texto?: string) => definir(texto ? { texto } : undefined), []);
  const { conteudo, saindo } = usePresenca(aviso);
  const toast = conteudo && <div data-saindo={saindo} inert={saindo} className="sucesso toast acoes" role="status">{conteudo.texto}
    <button className="icone" aria-label="Fechar aviso" onClick={() => anunciar()}>×</button></div>;
  return { anunciar, toast };
}
