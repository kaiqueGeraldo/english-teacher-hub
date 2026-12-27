"use client";

import { ArrowRight, Eye, EyeOff, LockKeyhole, Mail } from "lucide-react";
import { useState, type FormEvent } from "react";
import { entrar, mensagem } from "@/services/api";
import { inicio } from "@/lib/sessao";

export function Login({ motivo }: { motivo?: string }) {
  const [visivel, mostrar] = useState(false);
  const [erro, informar] = useState(motivo === "senha" ? "Senha atual incorreta. Entre novamente."
    : motivo === "sessao" ? "Sua sessão expirou ou o acesso foi revogado. Entre novamente." : "");
  const [ocupado, ocupar] = useState(false);
  async function enviar(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const dados = new FormData(event.currentTarget);
    informar("");
    ocupar(true);
    try {
      const conta = await entrar(String(dados.get("email")).trim(), String(dados.get("senha")));
      window.location.replace(inicio(conta));
    } catch (e) {
      informar(mensagem(e));
      ocupar(false);
    }
  }
  return <form className="acesso" onSubmit={enviar}>
    <p className="sobretitulo">Teacher Hub</p>
    <h1>Boas-vindas!</h1>
    <p className="muted">Entre para acessar sua conta.</p>
    <label htmlFor="email">E-mail</label>
    <div className="campo-login">
      <Mail aria-hidden />
      <input id="email" name="email" type="email" autoComplete="username" required placeholder="professor@exemplo.com" />
    </div>
    <label htmlFor="senha">Senha</label>
    <div className="campo-login">
      <LockKeyhole aria-hidden />
      <input id="senha" name="senha" required type={visivel ? "text" : "password"} autoComplete="current-password" placeholder="Digite sua senha" />
      <button className="icone" type="button" aria-label={visivel ? "Ocultar senha" : "Mostrar senha"} onClick={() => mostrar(!visivel)}>
        {visivel ? <EyeOff /> : <Eye />}
      </button>
    </div>
    {erro && <p role="alert">{erro}</p>}
    <button className="primario w-full mt-7" disabled={ocupado}>{ocupado ? "Entrando…" : "Entrar"}<ArrowRight /></button>
  </form>;
}
