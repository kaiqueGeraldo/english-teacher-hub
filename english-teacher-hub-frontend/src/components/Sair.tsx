"use client";

import { LogOut } from "lucide-react";
import { useState } from "react";
import { useConfirm } from "./ConfirmModalProvider";
import { sair } from "@/services/api";

export function Sair() {
  const confirmar = useConfirm();
  const [ocupado, ocupar] = useState(false);
  const [erro, informar] = useState(false);
  async function encerrar() {
    if (ocupado || !await confirmar({
      title: "Sair da conta?", description: "Você precisará entrar novamente para acessar sua agenda.",
      confirmLabel: "Sair", variant: "danger",
    })) return;
    ocupar(true);
    informar(false);
    try {
      await sair();
      window.location.replace("/login");
    } catch {
      ocupar(false);
      informar(true);
    }
  }
  return <div className="ml-auto md:ml-0 shrink-0">
    <button className="neutro" disabled={ocupado} onClick={encerrar}><LogOut /> Sair</button>
    {erro && <p role="alert">Falha ao sair. Tente novamente.</p>}
  </div>;
}
