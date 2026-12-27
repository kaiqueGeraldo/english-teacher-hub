import { Marca } from "@/components/Marca";
import { Login } from "@/screens/Login";
import { LivroIdiomas } from "./LivroIdiomas";
import "./login.css";

export default async function PaginaLogin({ searchParams }: { searchParams: Promise<{ motivo?: string }> }) {
  return <main className="login">
    <div className="painel">
      <Marca />
      <div className="chamada">
        <LivroIdiomas />
        <p>Um espaço para<br /><em>cada aluno.</em></p>
      </div>
    </div>
    <Login motivo={(await searchParams).motivo} />
  </main>;
}
