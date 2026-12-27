import { expect, it } from "vitest";
import { deslocar, diaISO, domingo, hojeSP, indice } from "@/lib/datas";

it("preserva datas civis na virada do ano", () => {
  expect(domingo("2027-01-01")).toBe("2026-12-27");
  expect(deslocar("2026-12-27", 7)).toBe("2027-01-03");
  expect(diaISO("2027-01-03")).toBe(7);
  expect(hojeSP(new Date("2027-01-01T01:00:00Z"))).toBe("2026-12-31");
});

it("troca a semana apenas à meia-noite de São Paulo", () => {
  expect(domingo(hojeSP(new Date("2027-01-03T02:59:59Z")))).toBe("2026-12-27");
  expect(domingo(hojeSP(new Date("2027-01-03T03:00:00Z")))).toBe("2027-01-03");
});

it("conta meias horas", () => {
  expect(indice("09:30") - indice("08:00")).toBe(3);
});
