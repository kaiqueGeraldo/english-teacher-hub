import { test, expect, type Page, type Locator } from "@playwright/test";
import { randomBytes, randomUUID } from "node:crypto";

const origem = "http://localhost:3000";
const headers = { Origin: origem };
const senha = () => randomBytes(20).toString("base64url");
const botao = (area: Page | Locator, name: string) => area.getByRole("button", { name, exact: true });

async function largura(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth
    && [...document.querySelectorAll("dialog[open]")].every(el => el.scrollWidth <= el.clientWidth))).toBe(true);
}

async function entrar(page: Page, email: string, segredo: string, destino: string) {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(segredo);
  await botao(page, "Entrar").click();
  await expect(page).toHaveURL(origem + destino);
  await expect(page.getByRole("heading", { level: 1 }).first()).toBeVisible();
  await largura(page);
}

async function trocar(page: Page, atual: string, nova: string) {
  await page.getByLabel("Senha atual", { exact: true }).fill(atual);
  await page.getByLabel("Nova senha", { exact: true }).fill(nova);
  await page.getByLabel("Confirmar nova senha", { exact: true }).fill(nova);
  await largura(page);
  await botao(page, "Salvar senha").click();
  await expect(page.getByText("Senha alterada com sucesso.")).toBeVisible();
}

async function sair(page: Page) {
  await botao(page, "Sair").click();
  await botao(page.getByRole("dialog"), "Sair").click();
  await expect(page).toHaveURL(origem + "/login");
  expect((await page.request.get("/api/auth/me")).status()).toBe(401);
}

test("RBAC, acesso temporário, agenda e revogação", async ({ page: admin, context, baseURL }, info) => {
  test.skip(process.env.HUB_E2E_CONTAS !== "1", "Requer ambiente local e autorização para gerar contas fictícias.");
  test.setTimeout(150_000);
  expect(baseURL).toBe(origem);
  const email = process.env.PROFESSOR_EMAIL;
  const segredo = process.env.PROFESSOR_PASSWORD;
  if (!email || !segredo) throw new Error("Configure as credenciais do administrador local.");
  const painel = "/admin/usuarios";
  await entrar(admin, email, segredo, painel);
  await expect(admin.getByRole("navigation").getByRole("link")).toHaveCount(1);
  await expect(admin.getByRole("link", { name: "Usuários" })).toBeVisible();
  await expect(botao(admin.getByRole("article").filter({ hasText: email }), "Desativar")).toBeDisabled();
  expect((await admin.request.get("/api/dashboard")).status()).toBe(403);
  for (const rota of ["/dashboard", "/alunos", "/agenda"]) {
    await admin.goto(rota);
    await expect(admin).toHaveURL(origem + painel);
  }

  // Uma aba do administrador e um segundo contexto com o mesmo perfil de dispositivo.
  const outro = await context.browser()!.newContext({ baseURL, viewport: admin.viewportSize(),
    isMobile: info.project.use.isMobile, hasTouch: info.project.use.hasTouch, locale: "pt-BR" });
  const page = await outro.newPage();
  const criados = new Set<string>();
  const modal = admin.getByRole("dialog");
  const busca = admin.getByRole("searchbox");

  async function gerar(acao: string, rota: string) {
    await botao(modal, "Gerar senha").click();
    const temporaria = await modal.getByLabel("Senha temporária", { exact: true }).inputValue();
    const resposta = admin.waitForResponse(r => r.url().endsWith(rota) && r.request().method() === "POST");
    await botao(modal, acao).click();
    const res = await resposta;
    expect(res.status()).toBe(acao === "Criar usuário" ? 201 : 204);
    if (res.status() === 201) criados.add((await res.json()).id);
    await expect(botao(modal, "Copiar acesso")).toBeVisible();
    await largura(admin);
    // Intercepta só a escrita na área de transferência para preservar o conteúdo pessoal.
    await admin.evaluate(() => {
      Object.defineProperty(navigator.clipboard, "writeText", { configurable: true,
        value: async (texto: string) => { document.body.dataset.copiado = String(texto.includes("Senha temporária: ")); } });
    });
    await botao(modal, "Copiar acesso").click();
    await expect(modal.getByText("Acesso copiado.")).toBeVisible();
    await expect(admin.locator("body")).toHaveAttribute("data-copiado", "true");
    await botao(modal, "Fechar").click();
    await expect(modal).toHaveCount(0);
    return temporaria;
  }

  try {
    for (const papel of ["ADMIN", "PROFESSOR"]) {
      const nome = "QA " + info.project.name + " " + randomUUID().slice(0, 8);
      const endereco = nome.replaceAll(" ", "-").toLowerCase() + "@example.invalid";
      const linha = admin.getByRole("article", { name: nome, exact: true });
      await botao(admin, "+ Novo usuário").click();
      await modal.getByLabel("Nome", { exact: true }).fill(nome);
      await modal.getByLabel("E-mail", { exact: true }).fill(endereco);
      await modal.getByLabel("Papel").selectOption(papel);
      await largura(admin);
      const temporaria = await gerar("Criar usuário", "/api/admin/usuarios");
      await busca.fill(endereco);
      await expect(linha.getByText("Troca pendente")).toBeVisible();
      await expect(admin.getByRole("article")).toHaveCount(1);
      await largura(admin);
      await entrar(page, endereco, temporaria, "/alterar-senha");
      await expect(page.getByRole("navigation")).toHaveCount(0);
      const destino = papel === "ADMIN" ? painel : "/dashboard";
      await page.goto(destino);
      await expect(page).toHaveURL(origem + "/alterar-senha");
      const bloqueio = await page.request.get("/api" + destino);
      expect(bloqueio.status()).toBe(403);
      expect((await bloqueio.json()).codigo).toBe("TROCA_SENHA_OBRIGATORIA");
      const pessoal = senha();
      await trocar(page, temporaria, pessoal);
      await expect(page).toHaveURL(origem + destino);
      await botao(page, "Alterar senha").click();
      const nova = senha();
      await trocar(page, pessoal, nova);
      await sair(page);
      await entrar(page, endereco, nova, destino);
      if (papel === "ADMIN") {
        await sair(page);
        continue;
      }
      await page.goto(painel);
      await expect(page).toHaveURL(origem + "/dashboard");
      expect((await page.request.get("/api/admin/usuarios")).status()).toBe(403);
      await botao(page, "Usar grade sugerida").click();
      await expect(page.getByRole("region", { name: "Grade semanal" })).toBeVisible();
      await largura(page);
      await page.getByRole("link", { name: "Alunos", exact: true }).click();
      await botao(page, "Novo aluno").click();
      const cadastro = page.getByRole("dialog");
      await cadastro.getByLabel(/^Nome/).fill("Aluno fictício");
      await cadastro.getByLabel(/^E-mail/).fill("aluno@example.invalid");
      await cadastro.getByLabel(/^Objetivo/).fill("Conversação");
      await botao(cadastro, "Salvar").click();
      await expect(botao(page, "Editar Aluno fictício")).toBeVisible();
      await largura(page);
      await admin.reload();
      await expect(linha.getByText("1 aluno")).toBeVisible();
      await botao(linha, "Redefinir senha").click();
      const reset = await gerar("Redefinir senha", "/redefinir-senha");
      await page.getByLabel("Buscar por nome").fill("fictício");
      await expect(page).toHaveURL(origem + "/alterar-senha");
      await trocar(page, reset, senha());
      await expect(page).toHaveURL(origem + "/dashboard");
      for (const acao of ["Desativar", "Ativar"]) {
        await botao(linha, acao).click();
        await botao(modal, acao).click();
        await expect(linha.getByText(acao === "Desativar" ? "Inativo" : "Ativo", { exact: true })).toBeVisible();
        if (acao === "Desativar") {
          await page.goto("/agenda");
          await expect(page).toHaveURL(origem + "/login?motivo=sessao");
          await expect(page.getByText(/acesso foi revogado/)).toBeVisible();
          expect((await outro.cookies()).some(c => c.name === "eth_session")).toBe(false);
        }
      }
    }
  } finally {
    await outro.close();
    for (const id of criados) {
      const res = await admin.request.patch("/api/admin/usuarios/" + id + "/status", { headers, data: { ativo: false } });
      expect(res.status()).toBe(204);
    }
  }
  await sair(admin);
});
