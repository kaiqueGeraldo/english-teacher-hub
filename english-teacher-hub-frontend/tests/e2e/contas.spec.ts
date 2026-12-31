import { test, expect, type Page, type Locator } from "@playwright/test";
import { brasileira, deslocar, domingo, hojeSP } from "../../src/lib/datas";
import { randomBytes, randomUUID } from "node:crypto";

const origem = process.env.APP_ORIGIN || "http://localhost:3000";
if (!/^http:\/\/localhost:\d+$/.test(origem)) throw new Error("Use uma origem local para a suíte de contas.");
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
  await admin.getByRole("article").filter({ hasText: email }).getByRole("button", { name: /Ações de/ }).click();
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
      await botao(page, papel === "ADMIN" ? "Configurações" : "Configurações e suporte").click();
      await page.getByRole("menuitem", { name: "Alterar senha" }).click();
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
      await page.getByRole("link", { name: "Aluno fictício", exact: true }).click();
      await page.getByRole("button", { name: /Documentos 0/ }).click();
      await botao(page, "+ Adicionar documento").click();
      const imagem = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=", "base64");
      await cadastro.getByLabel("Arquivo", { exact: true }).setInputFiles({
        name: "teste.png", mimeType: "image/png", buffer: imagem,
      });
      await cadastro.getByLabel(/^Título/).fill("Material de teste");
      await cadastro.getByLabel(/^Categoria/).selectOption("MATERIAL");
      await largura(page);
      await botao(cadastro, "Salvar documento").click();
      await expect(page.getByText("1 de 10 documentos")).toBeVisible();
      await largura(page);
      const caminho = await page.getByRole("link", { name: "Visualizar" }).getAttribute("href");
      const resposta = await page.request.get(origem + caminho);
      expect(resposta.headers()["content-security-policy"]).toBe("sandbox");
      expect(await resposta.body()).toEqual(imagem);
      await botao(page, "Excluir").click();
      await botao(cadastro, "Excluir").click();
      await expect(page.getByText("0 de 10 documentos")).toBeVisible();
      await page.goto("/alunos");
      await expect(botao(page, "Editar Aluno fictício")).toBeVisible();
      await largura(page);
      await admin.reload();
      await expect(linha.getByText("1 aluno")).toBeVisible();
      await linha.getByRole("button", { name: /Ações de/ }).click();
      await botao(linha, "Redefinir senha").click();
      const reset = await gerar("Redefinir senha", "/redefinir-senha");
      await page.getByLabel("Buscar por nome").fill("fictício");
      await expect(page).toHaveURL(origem + "/alterar-senha");
      await trocar(page, reset, senha());
      await expect(page).toHaveURL(origem + "/dashboard");
      for (const acao of ["Desativar", "Ativar"]) {
        await linha.getByRole("button", { name: /Ações de/ }).click();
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

test("cobrança, menor, cinco faixas e reutilização do horário fixo", async ({ page, baseURL }) => {
  test.skip(process.env.HUB_E2E_CONTAS !== "1", "Apenas com contas descartáveis.");
  test.setTimeout(150_000);
  page.setDefaultTimeout(12_000);
  expect(baseURL).toBe(origem);
  const email = randomUUID() + "@example.invalid";
  const senhaTemporaria = senha();
  await entrar(page, process.env.PROFESSOR_EMAIL!, process.env.PROFESSOR_PASSWORD!, "/admin/usuarios");
  const criado = await page.request.post("/api/admin/usuarios", { headers, data: {
    nome: "Docente de teste", email, senhaTemporaria, plano: "FUNDADOR",
  } });
  expect(criado.status()).toBe(201);
  const { id } = await criado.json();
  const rota = "/api/admin/usuarios/" + id;
  await page.reload();
  await page.getByRole("searchbox").fill(email);
  const linha = page.getByRole("article").filter({ hasText: email });
  await expect(linha.getByText(/Fundador.*29,90/)).toBeVisible();
  await botao(linha, "Assinatura").click();
  const modal = page.getByRole("dialog");
  await modal.getByRole("combobox", { name: "Plano", exact: true }).selectOption("PADRAO");
  await modal.getByLabel("Próximo vencimento").fill("2020-01-01");
  await largura(page);
  await botao(modal, "Salvar assinatura").click();
  await expect(linha.getByText("Em atraso")).toBeVisible();
  await linha.getByRole("button", { name: /Ações de/ }).click();
  await botao(linha, "Registrar pagamento").click();
  const salvar = page.waitForResponse("**" + rota + "/registrar-pagamento");
  await botao(modal, "Confirmar pagamento").click();
  expect((await salvar).status()).toBe(204);
  await expect(linha.getByText("Em dia")).toBeVisible();
  await linha.getByRole("button", { name: /Ações de/ }).click();
  await botao(linha, "Desfazer pagamento").click();
  await expect(modal.getByText(/01\/01\/2020/)).toBeVisible();
  await largura(page);
  const reversao = page.waitForResponse("**" + rota + "/desfazer-pagamento");
  await botao(modal, "Desfazer pagamento").click();
  expect((await reversao).status()).toBe(204);
  await expect(linha.getByText("Em atraso")).toBeVisible();
  await page.reload();
  await page.getByRole("searchbox").fill(email);
  await expect(linha.getByText("Em atraso")).toBeVisible();
  await linha.getByRole("button", { name: /Ações de/ }).click();
  await expect(botao(linha, "Desfazer pagamento")).toHaveCount(0);
  await page.keyboard.press("Escape");
  await sair(page);
  await entrar(page, email, senhaTemporaria, "/alterar-senha");
  await trocar(page, senhaTemporaria, senha());
  await botao(page, "Usar grade sugerida").click();
  await botao(page, "Disponibilidade").click();
  await botao(modal, "Aplicar o mesmo horário de segunda a sexta").click();
  await botao(modal, "Adicionar intervalo").click();
  await expect(modal.getByText("5 de 5 faixas")).toBeVisible();
  await expect(botao(modal, "Adicionar faixa")).toBeDisabled();
  await expect(botao(modal, "Adicionar intervalo")).toBeDisabled();
  await largura(page);
  const grade = page.waitForResponse(r => r.url().endsWith("/api/grades") && r.request().method() === "POST");
  await botao(modal, "Salvar").click();
  expect((await (await grade).json()).grade.faixas).toHaveLength(25);
  await expect(modal).toHaveCount(0);
  await page.goto("/alunos");
  await botao(page, "Novo aluno").click();
  await modal.getByLabel("Nome", { exact: true }).fill("Teste menor");
  await modal.getByLabel("Aluno menor de idade").check();
  await modal.getByLabel(/Nome do responsável/).fill("Contato de teste");
  await modal.getByLabel("E-mail do responsável").fill("contato@example.invalid");
  await modal.getByLabel("Objetivo", { exact: true }).fill("Teste");
  await largura(page);
  const aluno = page.waitForResponse(r => r.url().endsWith("/api/alunos") && r.request().method() === "POST");
  await botao(modal, "Salvar").click();
  const perfil = "/alunos/" + (await (await aluno).json()).id;
  await expect(page.getByText("Menor", { exact: true })).toBeVisible();
  await page.goto(perfil);
  await expect(page.getByRole("link", { name: "contato@example.invalid" })).toHaveAttribute("href", "mailto:contato@example.invalid");
  const segunda = deslocar(domingo(hojeSP()), 8);
  const agenda = "/agenda?data=" + segunda;
  const livre = botao(page, "Livre, " + brasileira(segunda) + ", 07:30 – 08:00");
  const aula = botao(page, "Teste menor, " + brasileira(segunda) + ", 07:30 – 08:30");
  async function reservar() {
    await livre.click();
    await botao(modal, "Toda semana").click();
    await modal.getByRole("combobox", { name: "Aluno", exact: true }).selectOption({ label: "Teste menor" });
    const lote = page.waitForResponse("**/api/recorrencias/lote");
    await botao(modal, "Salvar").click();
    expect((await lote).status()).toBe(201);
    await expect(aula).toBeVisible();
  }
  async function encerrar(data: string) {
    await aula.click();
    await botao(modal, "Encerrar fixo").click();
    const corte = modal.getByLabel("A partir de");
    await expect(corte).toHaveValue(segunda);
    if (data !== segunda) await corte.fill(data);
    await botao(modal, "Revisar encerramento").click();
    const resposta = page.waitForResponse("**/encerramento");
    await botao(page, "Confirmar encerramento").click();
    expect((await (await resposta).json()).recorrencia.ateExclusivo).toBe(data);
    await expect(modal).toHaveCount(0);
  }
  await page.goto(agenda);
  await reservar();
  await encerrar(deslocar(segunda, 1));
  await aula.click();
  await botao(modal, "Cancelar aula").click();
  await botao(modal, "Revisar cancelamento").click();
  await botao(page, "Confirmar cancelamento").click();
  await expect(livre).toBeVisible();
  await expect(botao(page, "Horários fixos (0)")).toBeVisible();
  await page.goto(perfil);
  await expect(page.getByText("Nenhum horário fixo.")).toBeVisible();
  await expect(page.getByText("Cancelada", { exact: true })).toBeVisible();
  await page.goto(agenda);
  await reservar();
  await encerrar(segunda);
  await expect(livre).toBeVisible();
  await reservar();
  await page.reload();
  await expect(aula).toHaveCount(1);
  await expect(botao(page, "Horários fixos (1)")).toBeVisible();
});
