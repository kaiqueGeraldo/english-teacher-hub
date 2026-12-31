"use client";

import { useState, type FormEvent } from "react";
import { useSaida } from "@/hooks/useSaida";
import { mensagem } from "@/services/api";
import { criarUsuario, redefinirSenha, type Usuario } from "@/services/usuarios";
import type { Papel } from "@/lib/sessao";
import { CamposAssinatura, lerAssinatura } from "./Assinatura";
import { Modal } from "./Modal";
import { CampoSenha, politica, senhaValida } from "./Senha";

function gerarSenha() {
  // 64 símbolos, seis bits uniformes por caractere.
  const alfabeto = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
  return Array.from(crypto.getRandomValues(new Uint8Array(20)), b => alfabeto[b & 63]).join("");
}

type Props = { usuario?: Usuario; fechar: (salvo: boolean) => void };

export function AcessoUsuario({ usuario, fechar }: Props) {
  const [papel, selecionar] = useState<Papel>("PROFESSOR");
  const [senha, definir] = useState("");
  const [acesso, mostrar] = useState("");
  const [erro, informar] = useState("");
  const [copiado, marcar] = useState(false);
  const [ocupado, ocupar] = useState(false);
  const saida = useSaida(() => fechar(!!acesso));
  const cancelar = () => { if (!ocupado) saida.fechar(); };

  async function salvar(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!senhaValida(senha)) return informar(politica);
    const dados = new FormData(e.currentTarget);
    const nome = String(dados.get("nome") ?? "").trim();
    if (!usuario && !nome) return informar("Informe o nome.");
    ocupar(true);
    informar("");
    try {
      let email;
      if (usuario) {
        await redefinirSenha(usuario.id, senha);
        email = usuario.email;
      } else {
        const conta = await criarUsuario({ nome, email: String(dados.get("email")).trim(),
          papel, ...(papel === "PROFESSOR" ? lerAssinatura(dados) : {}), senhaTemporaria: senha });
        email = conta.email;
      }
      mostrar(`Olá! Acesse o Teacher Hub em ${window.location.origin}/login\nE-mail: ${email}\nSenha temporária: ${senha}\nTroque a senha ao entrar.`);
      definir("");
    } catch (e) {
      informar(mensagem(e));
    } finally {
      ocupar(false);
    }
  }

  async function copiar() {
    try {
      await navigator.clipboard.writeText(acesso);
      informar("");
      marcar(true);
    } catch {
      informar("Selecione e copie o texto acima manualmente.");
    }
  }

  return <Modal tituloId="acesso" saindo={saida.saindo} onClose={cancelar}>
    {acesso ? <div className="editor">
      <h2 id="acesso">{usuario ? "Senha redefinida" : "Usuário criado"}</h2>
      <p>Copie o acesso agora. A senha deixará de aparecer ao fechar.</p>
      <p className="whitespace-pre-wrap select-all rounded-xl bg-emerald-50 p-4">{acesso}</p>
      {erro && <p role="alert">{erro}</p>}
      <div className="acoes justify-end">
        <span role="status">{copiado && "Acesso copiado."}</span>
        <button className="neutro" onClick={cancelar}>Fechar</button>
        <button className="primario" onClick={copiar}>Copiar acesso</button>
      </div>
    </div> : <form className="editor" onSubmit={salvar}>
      <h2 id="acesso">{usuario ? "Redefinir senha" : "Novo usuário"}</h2>
      {usuario ? <p>Crie uma senha temporária para <strong>{usuario.email}</strong>.</p> : <>
        <label>Nome<input name="nome" required maxLength={120} /></label>
        <label>E-mail<input name="email" type="email" required maxLength={254} autoComplete="off" /></label>
        <label>Papel<select name="papel" value={papel} onChange={e => selecionar(e.target.value as Papel)}>
          <option value="PROFESSOR">Professor</option><option value="ADMIN">Admin</option>
        </select></label>
        {papel === "PROFESSOR" && <CamposAssinatura />}
      </>}
      <CampoSenha nome="senhaTemporaria" rotulo="Senha temporária" valor={senha} mudar={definir} />
      <div className="acoes">
        <button type="button" className="neutro" disabled={ocupado} onClick={() => definir(gerarSenha())}>Gerar senha</button>
        <p className="muted flex-1">{politica}</p>
      </div>
      {erro && <p role="alert">{erro}</p>}
      <div className="acoes justify-end">
        <button className="neutro" type="button" disabled={ocupado} onClick={cancelar}>Cancelar</button>
        <button className="primario" disabled={ocupado}>{usuario ? "Redefinir senha" : "Criar usuário"}</button>
      </div>
    </form>}
  </Modal>;
}
