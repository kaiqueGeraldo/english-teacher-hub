import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import Link from "next/link";
import { CalendarDays, Users } from "lucide-react";
import { Marca } from "@/components/Marca";
import { Sair } from "@/components/Sair";
import { backend, cookieSessao } from "@/lib/backend";
import type { Professor } from "@/types/aluno";

export default async function Privado({ children }: { children: React.ReactNode }) {
  const token = (await cookies()).get(cookieSessao)?.value;
  if (!token) redirect("/login");
  const res = await backend("auth/user", token).catch(() => null);
  if (res?.status === 401) redirect("/login");
  if (!res?.ok) return <main className="container-app">
    <p role="alert">Serviço indisponível. <Link href="/alunos">Tentar novamente</Link></p>
    <Sair />
  </main>;
  const professor: Professor = await res.json();

  return <>
    <header>
      <div className="container-app flex items-center gap-10">
        <Marca />
        <nav><Link href="/agenda"><CalendarDays size={18} /> Agenda</Link>
          <Link href="/alunos"><Users size={18} /> Alunos</Link></nav>
        <span className="ml-auto hidden md:block truncate muted">{professor.email}</span>
        <Sair />
      </div>
    </header>
    <main className="container-app">{children}</main>
  </>;
}
