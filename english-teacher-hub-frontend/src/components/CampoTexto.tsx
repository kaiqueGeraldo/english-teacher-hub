import { useId, useState } from "react";

const limites = {
  observacaoNivel: 500, nome: 150, email: 254, objetivo: 1000, observacoes: 5000, observacoesCombinado: 5000,
  motivo: 300, tema: 150, materiais: 5000, tarefa: 5000, resumo: 5000, avancos: 5000, dificuldades: 5000,
};

export function CampoTexto({ nome, titulo, valor, amplo }: {
  nome: keyof typeof limites; titulo: string; valor?: string | null; amplo?: boolean;
}) {
  const id = useId();
  const [texto, definir] = useState(valor ?? "");
  const props = {
    id, name: nome, value: texto, maxLength: limites[nome], "aria-describedby": id + "-limite",
    required: ["nome", "objetivo", "tema", "resumo"].includes(nome),
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => definir(e.target.value),
  };
  return <div className={amplo ? "col-span-full" : undefined}>
    <div className="acoes justify-between mb-1"><label htmlFor={id}>{titulo}</label>
      <small id={id + "-limite"} className="muted">{texto.length}/{props.maxLength}</small></div>
    {nome === "email" || nome === "nome" || nome === "tema"
      ? <input {...props} type={nome === "email" ? "email" : "text"} /> : <textarea {...props} />}
  </div>;
}
