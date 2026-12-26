import { Marca } from "@/components/Marca";
import { Login } from "@/screens/Login";

export default function PaginaLogin() {
  return <main className="login">
    <div className="painel">
      <Marca />
      <div className="chamada">
        <div className="arte" aria-hidden>
          <span>Hello!</span><span>Hi!</span>
        </div>
        <p>Um espaço para cada aluno.</p>
      </div>
    </div>
    <Login />
  </main>;
}
