export const dias = ["Domingo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado"];
export const brasileira = (data: string) => data.split("-").reverse().join("/");
export const hojeSP = (agora = new Date()) =>
  new Intl.DateTimeFormat("sv-SE", { timeZone: "America/Sao_Paulo" }).format(agora);

const civil = (data: string) => new Date(data + "T12:00:00");
export const diaISO = (data: string) => civil(data).getDay() || 7;
export function deslocar(data: string, dias: number) {
  const d = civil(data);
  d.setDate(d.getDate() + dias);
  return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(v => String(v).padStart(2, "0")).join("-");
}
export const domingo = (data: string) => deslocar(data, -(diaISO(data) % 7));
export function indice(hora: string) {
  const [h, m] = hora.split(":").map(Number);
  return h * 2 + m / 30;
}
export const horas = Array.from({ length: 48 }, (_, i) =>
  String(Math.floor(i / 2)).padStart(2, "0") + (i % 2 ? ":30" : ":00"));

export const umaHora = (inicio: string) => ({ inicio, fim: horas[indice(inicio) + 2] ?? "23:30" });
