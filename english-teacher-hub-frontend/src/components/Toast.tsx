import { useEffect, useState } from "react";

export function useToast() {
  const [aviso, definir] = useState<{ texto: string }>();
  useEffect(() => {
    if (!aviso) return;
    const timer = setTimeout(() => definir(undefined), 4000);
    return () => clearTimeout(timer);
  }, [aviso]);
  const anunciar = (texto?: string) => definir(texto ? { texto } : undefined);
  const toast = aviso && <div className="sucesso toast acoes" role="status">{aviso.texto}
    <button className="icone" aria-label="Fechar aviso" onClick={() => anunciar()}>×</button></div>;
  return { anunciar, toast };
}
