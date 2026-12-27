import { expect, test, type Page } from "@playwright/test";

const email = process.env.PROFESSOR_EMAIL;
const senha = process.env.PROFESSOR_PASSWORD;
if (!email || !senha) {
  throw new Error("Defina PROFESSOR_EMAIL e PROFESSOR_PASSWORD do ambiente descartável.");
}
const origem = process.env.APP_ORIGIN || "http://localhost:3000";

function botao(page: Page, name: string) {
  return page.getByRole("button", { name, exact: true });
}

async function entrar(page: Page) {
  await page.goto("/login");
  await page.getByLabel("E-mail", { exact: true }).fill(email!);
  const campoSenha = page.getByLabel("Senha", { exact: true });
  await campoSenha.fill(senha!);
  const login = page.waitForResponse("**/api/auth/login");
  await campoSenha.press("Enter");
  const resposta = await login;
  expect(resposta.status()).toBe(200);
  await expect(page).toHaveURL(/\/dashboard$/);
  await expect(page.getByRole("heading", { name: "Pendências e preparação" })).toBeVisible();
  await page.getByRole("link", { name: "Alunos", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Alunos", exact: true })).toBeVisible();
  await expect(page).toHaveURL(/\/alunos$/);
}

test("agenda semanal com rolagem interna e navegação", async ({ page }, info) => {
  await entrar(page);
  await page.getByRole("link", { name: "Agenda" }).click();
  const quadro = page.getByRole("region", { name: "Grade semanal" });
  await expect(quadro.getByRole("button", { name: /Lara Nogueira/ })).toHaveCount(2);
  await expect(quadro.getByRole("button", { name: /Bruno Seixas.*14:00.*16:00/ })).toHaveCount(1);
  expect(await quadro.evaluate(el => el.scrollWidth > el.clientWidth)).toBe(info.project.name === "celular");
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await botao(page, "Próxima semana").click();
  await expect(quadro.getByRole("button", { name: /Bruno Seixas/ })).toHaveCount(1);
  await quadro.getByRole("button", { name: /Lara Nogueira/ }).first().click();
  await expect(page.getByText("Só esta aula")).toBeVisible();
  await page.keyboard.press("Escape");
  await botao(page, "Hoje").click();
  await expect(quadro.getByRole("button", { name: /Bruno Seixas/ })).toHaveCount(2);
  const pausa = quadro.getByRole("button", { name: /Intervalo.*11:00.*11:30/ }).first();
  const data = (await pausa.getAttribute("aria-label"))!.split(", ")[1];
  await pausa.click();
  const editor = page.getByRole("dialog");
  await editor.getByRole("combobox", { name: "Aluno", exact: true }).selectOption({ label: "Bruno Seixas" });
  await botao(page, "Salvar").click();
  await editor.getByRole("checkbox").check();
  await botao(page, "Salvar").click();
  await expect(editor).toBeHidden();
  await quadro.getByRole("button", { name: "Bruno Seixas, " + data + ", 11:00 – 12:00" }).click();
  await botao(page, "Cancelar aula").click();
  await botao(page, "Revisar cancelamento").click();
  await botao(page, "Confirmar cancelamento").click();
  // A confirmação e o editor coexistem durante a animação de saída.
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(botao(page, "Intervalo, " + data + ", 11:00 – 11:30")).toBeVisible();
});

test("login do BFF devolve apenas a identidade do professor", async ({ request }) => {
  // O redirecionamento da tela de login pode descartar o corpo da resposta no Chromium.
  const resposta = await request.post("/api/auth/login", {
    headers: { Origin: origem }, data: { email, senha },
  });
  expect(resposta.status()).toBe(200);
  expect(Object.keys(await resposta.json()).sort()).toEqual(["email", "id", "nome", "papel", "precisaTrocarSenha"]);
});

test("acesso privado, origem, sessão e saída", async ({ page, context }) => {
  expect((await page.request.get("/api/alunos")).status()).toBe(401);
  expect((await page.request.post("/api/auth/login", {
    headers: { Origin: "https://outra.example.invalid" }, data: {},
  })).status()).toBe(403);

  await page.goto("/alunos");
  await expect(page).toHaveURL(/\/login(\?.*)?$/);
  await page.getByLabel("E-mail", { exact: true }).fill(email);
  await page.getByLabel("Senha", { exact: true }).fill("credencial-invalida");
  await botao(page, "Entrar").click();
  await expect(page.getByText(/E-mail ou senha inválidos/i)).toBeVisible();
  await entrar(page);

  const lerCookie = async () => (await context.cookies()).find((c) => c.name === "eth_session");
  const cookie = await lerCookie();
  expect(cookie?.httpOnly).toBe(true);
  expect(cookie?.sameSite).toBe("Lax");
  if (process.env.E2E_PRODUCTION === "true") expect(cookie?.secure).toBe(true);
  expect(Math.abs((cookie?.expires ?? 0) - Date.now() / 1000 - 86400)).toBeLessThan(60);
  expect(await page.evaluate(() => document.cookie.includes("eth_session"))).toBe(false);
  const identidade = await page.request.get("/api/auth/me");
  expect(identidade.status()).toBe(200);
  expect(Object.keys(await identidade.json()).sort()).toEqual(["email", "id", "nome", "papel", "precisaTrocarSenha"]);
  expect(await page.evaluate(() => Object.values(localStorage).some(valor =>
    typeof valor === "string" && /eyJ[\w-]+\.[\w-]+\.[\w-]+/.test(valor)))).toBe(false);
  const posicao = () => page.locator("header .container-app").evaluate(el => el.getBoundingClientRect().left);
  const antes = await posicao();
  await botao(page, "Sair").click();
  const confirmacao = page.getByRole("dialog", { name: "Sair da conta?" });
  await expect(confirmacao).toBeVisible();
  expect(await posicao()).toBe(antes);
  await confirmacao.getByRole("button", { name: "Cancelar" }).click();
  await expect(confirmacao).toBeHidden();
  expect(await posicao()).toBe(antes);
  expect((await lerCookie())?.value === cookie?.value).toBe(true);
  await botao(page, "Sair").click();
  await confirmacao.getByRole("button", { name: "Sair" }).click();
  await expect(page).toHaveURL(/\/login$/);
  expect(await lerCookie()).toBeUndefined();
  expect((await page.request.get("/api/auth/me")).status()).toBe(401);

  await context.addCookies([{ name: "eth_session", value: "invalido", url: origem, httpOnly: true }]);
  const logout = await page.request.post("/api/auth/logout", { headers: { Origin: origem } });
  expect(logout.status()).toBe(204);
  expect(await lerCookie()).toBeUndefined();
});

test("paginação, filtros, edição concorrente e exclusão", async ({ page }, info) => {
  await entrar(page);
  const nome = "Aluno Teste " + info.project.name;
  await expect(page.getByText("Ana Aurora", { exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await botao(page, "Próxima página").click();
  await expect(page.getByText("Mauro Mar", { exact: true })).toBeVisible();
  await botao(page, "Página anterior").click();
  await expect(page.getByText("Ana Aurora", { exact: true })).toBeVisible();

  await botao(page, "Novo aluno").click();
  const janela = page.getByRole("dialog");
  if (await page.evaluate(() => CSS.supports("appearance", "base-select") && CSS.supports("selector(:open)"))) {
    const pais = janela.getByLabel("País do WhatsApp");
    await pais.click();
    await expect.poll(() => pais.evaluate(el => el.matches(":open"))).toBe(true);
    await page.keyboard.press("Escape");
    await expect.poll(() => pais.evaluate(el => el.matches(":open"))).toBe(false);
    await expect(janela).toBeVisible();
  }
  await janela.getByLabel(/^Nome/).fill(nome);
  await janela.getByLabel(/^E-mail/).fill("aluno@example.invalid");
  const objetivo = janela.getByLabel(/^Objetivo/);
  await objetivo.fill("Viajar");
  const criacao = page.waitForResponse((r) => r.url().endsWith("/api/alunos") && r.request().method() === "POST");
  await botao(page, "Salvar").click();
  const criado = await criacao;
  expect(criado.status()).toBe(201);
  const aluno = await criado.json();
  const caminho = "/api/alunos/" + aluno.id;
  await expect(janela).toBeHidden();

  const busca = page.getByLabel("Buscar por nome");
  await busca.fill(nome.toLowerCase());
  const editar = botao(page, "Editar " + nome);
  await expect(editar).toBeVisible();
  await expect(page.getByText("Ana Aurora", { exact: true })).toBeHidden();
  const status = page.getByLabel("Filtrar por status");
  await status.selectOption("PAUSADO");
  await expect(page.getByText("Nenhum aluno encontrado")).toBeVisible();
  await status.selectOption("ATIVO");
  await editar.click();
  await expect(objetivo).toHaveValue("Viajar");
  await objetivo.fill("Viajar e trabalhar");
  const alterado = await page.request.put(caminho, {
    headers: { Origin: origem },
    data: {
      nome, email: aluno.email, nivel: aluno.nivel, cor: aluno.cor, status: aluno.status,
      versao: aluno.versao, objetivo: "Atualizado em outra aba",
    },
  });
  expect(alterado.status()).toBe(200);
  expect(await alterado.json()).toMatchObject({ versao: aluno.versao + 1, objetivo: "Atualizado em outra aba" });
  expect(await (await page.request.get(caminho)).json()).toMatchObject({
    id: aluno.id, versao: aluno.versao + 1, objetivo: "Atualizado em outra aba",
  });
  const conflito = page.waitForResponse((r) => r.url().endsWith(caminho) && r.request().method() === "PUT");
  await botao(page, "Salvar").click();
  const resposta = await conflito;
  expect(resposta.status()).toBe(409);
  expect((await resposta.json()).codigo).toBe("VERSAO_DESATUALIZADA");
  const alerta = janela.getByRole("alert");
  await expect(alerta).toContainText(/Cadastro desatualizado/i);
  await expect(objetivo).toHaveValue("Viajar e trabalhar");
  await botao(page, "Revisar alterações").click();
  await expect(alerta).toContainText("Atualizado em outra aba");
  await botao(page, "Manter meu formulário").click();
  await expect(objetivo).toHaveValue("Viajar e trabalhar");
  await objetivo.fill("Conversação");
  await botao(page, "Salvar").click();
  await expect(janela).toBeHidden();
  await expect.poll(async () => (await (await page.request.get(caminho)).json()).objetivo).toBe("Conversação");
  await botao(page, "Excluir " + nome).click();
  await botao(page, "Confirmar exclusão").click();
  await expect(editar).toBeHidden();
  await expect.poll(async () => (await page.request.get(caminho)).status()).toBe(404);
});

test("corrige registro pela agenda e consulta reforços e plano no perfil", async ({ page }, info) => {
  await entrar(page);
  await page.getByRole("link", { name: "Agenda" }).click();
  await botao(page, "Semana anterior").click();
  const quadro = page.getByRole("region", { name: "Grade semanal" });
  const aula = quadro.getByRole("button", { name: /Lara Nogueira/ });
  await expect(aula).toHaveCount(1);
  await aula.click();
  const editor = page.getByRole("dialog");
  const dificuldade = "Revisar perguntas · " + info.project.name;
  await editor.getByLabel("Dificuldades", { exact: true }).fill(dificuldade);
  await botao(page, "Salvar correção").click();
  await expect(editor).toBeHidden();
  await expect(page.getByText("Atualizando semana…")).toHaveCount(0);
  await aula.click();
  await editor.getByRole("link", { name: "Perfil do aluno" }).click();
  await expect(page.getByRole("heading", { name: "Próxima aula" })).toBeVisible();
  await expect(page.getByRole("link", { name: /example.invalid\/dialogo/ })).toBeVisible();
  await expect(page.getByText(dificuldade, { exact: true }).first()).toBeVisible();
  await expect(page.getByRole("heading", { name: "Histórico de aulas" })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});
