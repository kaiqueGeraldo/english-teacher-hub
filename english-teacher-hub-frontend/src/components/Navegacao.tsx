"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { CalendarDays, House, Users } from "lucide-react";

export function Navegacao() {
  const caminho = usePathname();
  return <nav>
    <Link href="/dashboard" aria-current={caminho === "/dashboard" ? "page" : undefined}><House size={18} /> Início</Link>
    <Link href="/agenda" aria-current={caminho === "/agenda" ? "page" : undefined}><CalendarDays size={18} /> Agenda</Link>
    <Link href="/alunos" aria-current={caminho.startsWith("/alunos") ? "page" : undefined}><Users size={18} /> Alunos</Link>
  </nav>;
}
