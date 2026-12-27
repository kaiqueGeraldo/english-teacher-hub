import { test, expect, type Page } from "@playwright/test";
import { randomBytes } from "node:crypto";

const origem = "http://localhost:3317";
const headers = { Origin: origem };
const gerar = () => randomBytes(24).toString("base64url");

async function entrar(page: Page, email: string, senha: string) {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(senha);
  await page.getByRole("button", { name: "Entrar" }).click();
  await expect(page).toHaveURL(origem + "/alterar-senha");
}

async function trocar(page: Page, senha: string, destino: string) {
  const nova = gerar();
  await page.getByLabel("Senha atual", { exact: true }).fill(senha);
  await page.getByLabel("Nova senha", { exact: true }).fill(nova);
  await page.getByLabel("Confirmar nova senha", { exact: true }).fill(nova);
  await page.getByRole("button", { name: "Salvar senha" }).click();
  await expect(page).toHaveURL(origem + destino);
  await expect(page.getByText("Senha alterada com sucesso.")).toBeVisible();
  return nova;
}

test("primeiro ADMIN e duas agendas independentes", async ({ page, baseURL, browser }, info) => {
  const senha = process.env.HUB_BOOTSTRAP_TESTE;
  test.skip(!senha, "Requer banco descartável novo por projeto.");
  expect(baseURL).toBe(origem);
  const email = "bootstrap@example.invalid";
  await entrar(page, email, senha!);
  await expect(page.getByRole("navigation")).toHaveCount(0);
  await page.goto("/admin/usuarios");
  await expect(page).toHaveURL(origem + "/alterar-senha");
  const bloqueio = await page.request.get("/api/admin/usuarios");
  expect(bloqueio.status()).toBe(403);
  expect((await bloqueio.json()).codigo).toBe("TROCA_SENHA_OBRIGATORIA");
  const nova = await trocar(page, senha!, "/admin/usuarios");
  await page.getByRole("button", { name: "Sair" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Sair" }).click();
  await expect(page).toHaveURL(origem + "/login");
  const login = (valor: string) => page.request.post("/api/auth/login", { headers, data: { email, senha: valor } });
  expect((await login(senha!)).status()).toBe(401);
  expect((await (await login(nova)).json()).precisaTrocarSenha).toBe(false);

  const contextos = [];
  try {
    const grades = [];
    for (const nome of ["Primeiro", "Segundo"]) {
      const email = nome.toLowerCase() + "@example.invalid";
      const senhaTemporaria = gerar();
      const criado = await page.request.post("/api/admin/usuarios", { headers, data: { nome, email, senhaTemporaria } });
      expect(criado.status()).toBe(201);
      const contexto = await browser.newContext({ baseURL, viewport: page.viewportSize(),
        isMobile: info.project.use.isMobile, hasTouch: info.project.use.hasTouch });
      contextos.push(contexto);
      const docente = await contexto.newPage();
      await entrar(docente, email, senhaTemporaria);
      await trocar(docente, senhaTemporaria, "/dashboard");
      const titulo = docente.getByRole("heading", { name: "Configure sua disponibilidade" });
      await expect(titulo).toBeVisible();
      await expect(docente.getByText("Horários livres")).toHaveCount(0);
      expect(await docente.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
      expect(await (await docente.request.get("/api/grades")).json()).toEqual({ revisao: 0, itens: [] });
      if (nome === "Primeiro") {
        await docente.getByRole("button", { name: "Usar grade sugerida" }).click();
      } else {
        await docente.getByRole("link", { name: "Agenda", exact: true }).click();
        await expect(docente).toHaveURL(origem + "/agenda");
        await expect(titulo).toBeVisible();
        const personalizar = docente.getByRole("button", { name: "Personalizar grade" });
        await personalizar.click();
        const modal = docente.getByRole("dialog");
        await modal.getByLabel("Estado").first().selectOption("BLOQUEADO");
        await modal.getByRole("button", { name: "Cancelar" }).click();
        await expect(modal).toHaveCount(0);
        expect((await (await docente.request.get("/api/grades")).json()).itens).toHaveLength(0);
        await personalizar.click();
        await expect(modal.getByLabel("Estado").first()).toHaveValue("LIVRE");
        expect(await modal.evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true);
        await modal.getByLabel("Estado").first().selectOption("BLOQUEADO");
        await modal.getByRole("button", { name: "Salvar grade" }).click();
      }
      await expect(docente.getByRole("region", { name: "Grade semanal" })).toBeVisible();
      await expect(docente.getByRole("button", { name: "Horários livres" })).toBeVisible();
      const grade = await (await docente.request.get("/api/grades")).json();
      expect(grade.revisao).toBe(1);
      expect(grade.itens).toHaveLength(1);
      expect(grade.itens[0].faixas).toHaveLength(15);
      expect(grade.itens[0].faixas[0]).toMatchObject({ diaSemana: 1, inicio: "07:00", fim: "11:00",
        tipo: nome === "Primeiro" ? "LIVRE" : "BLOQUEADO" });
      grades.push(grade);
      await docente.goto("/dashboard");
      await expect(docente.getByRole("heading", { name: "Início" })).toBeVisible();
      await expect(titulo).toHaveCount(0);
    }
    expect(grades[0].itens[0].id).not.toBe(grades[1].itens[0].id);
    expect(await (await contextos[0].request.get("/api/grades")).json()).toEqual(grades[0]);
    expect(await (await contextos[1].request.get("/api/grades")).json()).toEqual(grades[1]);
  } finally {
    for (const contexto of contextos) await contexto.close();
  }
});
