"use client";

import { createContext, useContext, useEffect, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { redirecionar, type Identidade } from "@/lib/sessao";
import type { Suporte } from "@/lib/suporte.server";
import { Configuracoes } from "./Configuracoes";
import { Marca } from "./Marca";
import { Navegacao } from "./Navegacao";
import { Sair } from "./Sair";
import { useToast } from "./Toast";

const Conta = createContext<Identidade | null>(null);

export function useConta() {
  const conta = useContext(Conta);
  if (!conta) throw new Error("Sessão ausente");
  return conta;
}

export function AreaPrivada({ conta, suporte, children }: { conta: Identidade; suporte?: Suporte; children: ReactNode }) {
  const destino = redirecionar(conta, usePathname());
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
        {!conta.precisaTrocarSenha && <Configuracoes conta={conta} suporte={suporte} anunciar={anunciar} />}
        <Sair />
      </div>
    </header>
    <main className="container-app">{children}</main>
    {toast}
  </Conta.Provider>;
}
