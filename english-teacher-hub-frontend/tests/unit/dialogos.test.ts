import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { expect, it } from "vitest";

it("não usa diálogos de navegador na aplicação", () => {
  const fontes = readdirSync("src", { recursive: true, encoding: "utf8" }).filter(p => /\.[jt]sx?$/.test(p));
  expect(fontes.length).toBeGreaterThan(0);
  for (const arquivo of fontes) {
    const codigo = readFileSync(join("src", arquivo), "utf8");
    expect(codigo, arquivo).not.toMatch(/\b(?:alert|confirm|prompt)\s*\(|\b(?:window|globalThis)\.(?:alert|confirm|prompt)\b/);
  }
});
