import { Marca } from "@/components/Marca";
import { Login } from "@/screens/Login";

export default async function PaginaLogin({ searchParams }: { searchParams: Promise<{ motivo?: string }> }) {
  return <main className="login">
    <div className="painel">
      <Marca />
      <div className="chamada">
        <div className="arte" aria-hidden>
          <span>Olá!</span><span>¡Hola!</span>
        </div>
        <p>Um espaço para cada aluno.</p>
      </div>
    </div>
    <Login motivo={(await searchParams).motivo} />
  </main>;
}
