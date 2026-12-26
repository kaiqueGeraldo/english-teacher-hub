"use client";

import { LogOut } from "lucide-react";
import { useState } from "react";
import { sair } from "@/services/api";

export function Sair() {
  const [erro, informar] = useState(false);
  async function encerrar() {
    try {
      await sair();
      window.location.replace("/login");
    } catch {
      informar(true);
    }
  }
  return <div className="ml-auto md:ml-0 shrink-0">
    <button className="neutro" onClick={encerrar}><LogOut /> Sair</button>
    {erro && <p role="alert">Falha ao sair. Tente novamente.</p>}
  </div>;
}
