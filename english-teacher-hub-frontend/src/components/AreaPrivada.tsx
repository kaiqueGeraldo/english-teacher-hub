"use client";

import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { redirecionar, type Identidade } from "@/lib/sessao";
import { useSaida } from "@/hooks/useSaida";
import { Marca } from "./Marca";
import { Navegacao } from "./Navegacao";
import { Sair } from "./Sair";
import { Modal } from "./Modal";
import { FormularioSenha } from "./Senha";
import { useToast } from "./Toast";

const Conta = createContext<Identidade | null>(null);

export function useConta() {
  const conta = useContext(Conta);
  if (!conta) throw new Error("Sessão ausente");
  return conta;
}

export function AreaPrivada({ conta, children }: { conta: Identidade; children: ReactNode }) {
  const destino = redirecionar(conta, usePathname());
  const [aberto, abrir] = useState(false);
  const { saindo, fechar } = useSaida(() => abrir(false));
  const { toast, anunciar } = useToast();

  useEffect(() => {
    if (destino) window.location.replace(destino);
  }, [destino]);

  useEffect(() => {
    const url = new URL(window.location.href);
    if (url.searchParams.get("senhaAlterada") !== "1") return;
    url.searchParams.delete("senhaAlterada");
    window.history.replaceState(window.history.state, "", url);
    anunciar("Senha alterada com sucesso.");
  }, [anunciar]);

  if (destino) return null;
  return <Conta.Provider value={conta}>
    <header>
      <div className="container-app barra">
        <Marca />
        {!conta.precisaTrocarSenha && <Navegacao admin={conta.papel === "ADMIN"} />}
        <div className="identificacao">
          <span className="truncate">{conta.nome}</span>
          {conta.papel === "ADMIN" && <span className="nivel">Admin</span>}
        </div>
        {!conta.precisaTrocarSenha && <button className="text-emerald-800" onClick={() => abrir(true)}>Alterar senha</button>}
        <Sair />
      </div>
    </header>
    <main className="container-app">{children}</main>
    {aberto && <Modal tituloId="troca" saindo={saindo} onClose={fechar}>
      <h2 id="troca">Alterar senha</h2>
      <FormularioSenha cancelar={fechar} concluir={() => { fechar(); anunciar("Senha alterada com sucesso."); }} />
    </Modal>}
    {toast}
  </Conta.Provider>;
}
