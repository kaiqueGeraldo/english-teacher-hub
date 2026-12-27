import { useEffect, useRef, useState } from "react";
import { carregar } from "@/services/agenda";
import { mensagem } from "@/services/api";
import { domingo, hojeSP } from "@/lib/datas";
import type { Painel } from "@/types/agenda";

export function useAgenda(dataInicial?: string) {
  const [painel, setPainel] = useState<Painel>();
  const [erro, setErro] = useState("");
  const [lendo, setLendo] = useState(false);
  const atual = useRef<AbortController | null>(null);

  async function atualizar(inicio: string) {
    atual.current?.abort();
    const controle = new AbortController();
    atual.current = controle;
    setLendo(true);
    setErro("");
    try {
      const dados = await carregar(inicio, controle.signal);
      if (!controle.signal.aborted) {
        setPainel(dados);
        return true;
      }
    } catch (e) {
      if (!controle.signal.aborted) setErro(mensagem(e));
    } finally {
      if (!controle.signal.aborted) setLendo(false);
    }
    return false;
  }

  useEffect(() => {
    void Promise.resolve().then(() => atualizar(domingo(dataInicial ?? hojeSP())));
    return () => atual.current?.abort();
  }, [dataInicial]);
  return { painel, erro, lendo, atualizar };
}
