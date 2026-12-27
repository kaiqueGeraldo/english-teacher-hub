"use client";

import { Eye, EyeOff } from "lucide-react";
import { useId, useState, type FormEvent } from "react";
import { alterarSenha, mensagem } from "@/services/api";

export const politica = "Use pelo menos 8 caracteres e no máximo 72 bytes em UTF-8.";

export function senhaValida(valor: string) {
  return !!valor.trim() && Array.from(valor).length >= 8 && new TextEncoder().encode(valor).length <= 72;
}

type CampoProps = { nome: string; rotulo: string; valor?: string; mudar?: (valor: string) => void };

export function CampoSenha({ nome, rotulo, valor, mudar }: CampoProps) {
  const id = useId();
  const [visivel, mostrar] = useState(false);
  return <div>
    <label htmlFor={id}>{rotulo}</label>
    <div className="relative mt-1">
      <input id={id} name={nome} required type={visivel ? "text" : "password"} style={{ paddingRight: 48 }}
        autoComplete={nome === "senhaAtual" ? "current-password" : "new-password"}
        value={valor} onChange={mudar && (e => mudar(e.target.value))} />
      <button className="icone absolute right-1 top-1" type="button" onClick={() => mostrar(!visivel)}
        aria-label={(visivel ? "Ocultar " : "Mostrar ") + rotulo.toLowerCase()}>
        {visivel ? <EyeOff /> : <Eye />}
      </button>
    </div>
  </div>;
}

export function FormularioSenha({ cancelar, concluir }: { cancelar?: () => void; concluir: () => void }) {
  const [erro, informar] = useState("");
  const [ocupado, ocupar] = useState(false);
  async function enviar(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const dados = new FormData(event.currentTarget);
    const atual = String(dados.get("senhaAtual"));
    const nova = String(dados.get("novaSenha"));
    if (!senhaValida(nova)) return informar(politica);
    if (nova === atual) return informar("Escolha uma senha diferente da atual.");
    if (nova !== dados.get("confirmacao")) return informar("A confirmação não corresponde à nova senha.");
    ocupar(true);
    informar("");
    try {
      await alterarSenha(atual, nova);
      concluir();
    } catch (e) {
      informar(mensagem(e));
      ocupar(false);
    }
  }
  return <form className="editor mt-5" onSubmit={enviar}>
    <CampoSenha nome="senhaAtual" rotulo="Senha atual" />
    <CampoSenha nome="novaSenha" rotulo="Nova senha" />
    <p className="muted">{politica}</p>
    <CampoSenha nome="confirmacao" rotulo="Confirmar nova senha" />
    {erro && <p role="alert">{erro}</p>}
    <div className="acoes justify-end">
      {cancelar && <button className="neutro" type="button" disabled={ocupado} onClick={cancelar}>Cancelar</button>}
      <button className="primario" disabled={ocupado}>Salvar senha</button>
    </div>
  </form>;
}
