import { usePathname } from "next/navigation";
import { useState } from "react";
import type { Identidade } from "@/lib/sessao";
import type { Suporte } from "@/lib/suporte.server";
import { useToast } from "./Toast";

export function Contato({ conta, suporte, fechar }: { conta: Identidade; suporte?: Suporte; fechar: () => void }) {
  const rota = usePathname();
  const mensagem = `Olá! Sou ${conta.nome} (${conta.email}) e preciso de ajuda no Teacher Hub (tela: ${rota}).`;
  const { whatsapp, email, horario, nome } = suporte ?? {};
  const { toast, anunciar } = useToast();
  const [erro, falhou] = useState(false);

  async function copiar(endereco: string) {
    try {
      await navigator.clipboard.writeText(endereco);
      falhou(false);
      anunciar("E-mail copiado.");
    } catch {
      anunciar();
      falhou(true);
    }
  }

  return <div className="grid gap-4">
    <div className="flex items-center justify-between">
      <h2 id="suporte">Suporte e contato</h2>
      <button className="icone" aria-label="Fechar" onClick={fechar}>×</button>
    </div>
    <p>Tem uma dúvida, encontrou um erro ou quer dar uma sugestão? Fale com a gente.</p>
    <div>
      <strong>{nome}</strong>
      {horario && <p className="muted">Atendimento: {horario}</p>}
    </div>
    {whatsapp && <section className="cartao grid justify-items-start gap-2">
      <strong>WhatsApp</strong>
      <p>{whatsapp.formatado}</p>
      <a className="acao-suporte primario" target="_blank" rel="noopener noreferrer"
        href={`https://wa.me/${whatsapp.numero}?text=${encodeURIComponent(mensagem)}`}>Chamar no WhatsApp</a>
    </section>}
    {email && <section className="cartao grid gap-2">
      <strong>E-mail</strong>
      <p className="select-all">{email}</p>
      <div className="acoes">
        <button className="neutro min-w-36" onClick={() => copiar(email)}>{toast && !erro ? "Copiado!" : "Copiar e-mail"}</button>
        <a className="acao-suporte neutro" href={`mailto:${email}?subject=Suporte%20Teacher%20Hub`}>Enviar e-mail</a>
      </div>
      {erro && <p role="alert">Não foi possível copiar. Selecione o endereço acima para copiar manualmente.</p>}
    </section>}
    {!whatsapp && !email && <p className="cartao muted">Os canais de suporte ainda não estão disponíveis. Tente novamente mais tarde.</p>}
    {toast}
  </div>;
}
