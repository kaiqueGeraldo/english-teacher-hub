import { useEffect, useState } from "react";
import { listar, mensagem } from "@/services/api";
import type { Filtros, Pagina } from "@/types/aluno";

const inicio: Filtros = { nome: "", status: "", page: 0 };

export function useAlunos() {
  const [filtros, definir] = useState(inicio);
  const [dados, preencher] = useState<Pagina>();
  const [erro, informar] = useState("");

  function buscar(mudancas: Partial<Filtros>) {
    informar("");
    preencher(undefined);
    definir(prev => ({ ...prev, page: 0, ...mudancas }));
  }

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    const timer = setTimeout(async () => {
      try {
        const pagina = await listar(filtros, signal);
        if (signal.aborted) return;
        if (pagina.page > 0 && !pagina.itens.length) {
          definir({ ...filtros, page: Math.max(0, Math.ceil(pagina.total / pagina.size) - 1) });
        } else preencher(pagina);
      } catch (e) {
        if (!signal.aborted) informar(mensagem(e));
      }
    }, filtros.nome ? 250 : 0);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [filtros]);

  return { dados, erro, filtros, buscar };
}
