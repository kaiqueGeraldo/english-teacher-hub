"use client";

import { useConta } from "@/components/AreaPrivada";
import { FormularioSenha } from "@/components/Senha";
import { inicio } from "@/lib/sessao";

export default function TrocaObrigatoria() {
  const conta = useConta();
  function concluir() {
    const destino = inicio({ ...conta, precisaTrocarSenha: false });
    window.location.replace(destino + "?senhaAlterada=1");
  }
  return <section className="lista mx-auto max-w-lg p-6">
    <h1>Alterar senha</h1>
    <p className="muted">Para continuar, substitua sua senha temporária por uma senha pessoal.</p>
    <FormularioSenha concluir={concluir} />
  </section>;
}
