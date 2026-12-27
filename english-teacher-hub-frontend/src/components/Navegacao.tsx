"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { CalendarDays, House, Users } from "lucide-react";

export function Navegacao({ admin }: { admin: boolean }) {
  const caminho = usePathname();
  if (admin) return <nav><Link href="/admin/usuarios" aria-current="page"><Users size={18} /> Usuários</Link></nav>;
  return <nav>
    <Link href="/dashboard" aria-current={caminho === "/dashboard" ? "page" : undefined}><House size={18} /> Início</Link>
    <Link href="/agenda" aria-current={caminho === "/agenda" ? "page" : undefined}><CalendarDays size={18} /> Agenda</Link>
    <Link href="/alunos" aria-current={caminho.startsWith("/alunos") ? "page" : undefined}><Users size={18} /> Alunos</Link>
  </nav>;
}
