// @vitest-environment jsdom
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { cleanup, render, screen, within, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ConfirmModalProvider } from "@/components/ConfirmModalProvider";
import { AreaPrivada } from "@/components/AreaPrivada";
import { senhaValida } from "@/components/Senha";
import { Usuarios } from "@/screens/Usuarios";
import Troca from "@/app/(privado)/alterar-senha/page";
import { usePathname } from "next/navigation";
import { lerSuporte } from "@/lib/suporte.server";

vi.mock("next/navigation", () => ({ usePathname: vi.fn() }));
const admin = { id: "1", nome: "Admin teste", papel: "ADMIN", email: "a@example.invalid", ativo: true, precisaTrocarSenha: false } as const;
const professor = { id: "2", nome: "Docente", papel: "PROFESSOR", email: "b@example.invalid", ativo: true, precisaTrocarSenha: true, totalAlunos: 3, plano: "PADRAO", valorMensal: 39.9, situacaoCobranca: "EM_ATRASO", vencimentoSugerido: "2027-02-28" } as const;
beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.unstubAllEnvs(); vi.restoreAllMocks(); });

const botao = (name: string) => screen.getByRole("button", { name });
async function painel(cobranca = {}) {
  vi.mocked(usePathname).mockReturnValue("/admin/usuarios");
  const user = userEvent.setup();
  const enviar = vi.fn(async (_url: string, opcoes: RequestInit) => {
    if (opcoes.method === "GET") return Response.json([admin, { ...professor, ...cobranca }]);
    if (_url === "/api/admin/usuarios") return Response.json(professor, { status: 201 });
    return new Response(null, { status: 204 });
  });
  vi.stubGlobal("fetch", enviar);
  render(<ConfirmModalProvider><AreaPrivada conta={admin}><Usuarios /></AreaPrivada></ConfirmModalProvider>);
  await screen.findByText("Docente");
  return { user, enviar };
}

it("mostra apenas Usuários para admin, filtra a lista e protege a própria conta", async () => {
  const { user } = await painel();
  expect(screen.getAllByRole("link").map(a => a.textContent?.trim())).toEqual(["Usuários"]);
  expect(screen.getByText("3 alunos")).toBeTruthy();
  expect(screen.getByText("Troca pendente")).toBeTruthy();
  const eu = within(screen.getByRole("article", { name: admin.nome }));
  expect(screen.getByText("Usuário")).toBeTruthy();
  const menu = eu.getByRole("button", { name: /Ações de/ });
  await user.click(menu);
  expect(eu.queryByText("Registrar pagamento")).toBeNull();
  expect(eu.getByText("Desativar").hasAttribute("disabled")).toBe(true);
  await user.keyboard("{Escape}");
  expect(eu.queryByText("Desativar")).toBeNull();
  expect(document.activeElement).toBe(menu);
  await user.click(menu);
  await user.click(screen.getByText("Usuário"));
  expect(eu.queryByText("Desativar")).toBeNull();
  const busca = screen.getByRole("searchbox");
  for (const termo of ["DOC", "b@"]) {
    await user.type(busca, termo);
    expect(screen.getAllByRole("article")).toHaveLength(1);
    expect(screen.getByText("Docente")).toBeTruthy();
    await user.clear(busca);
  }
  await user.selectOptions(screen.getByLabelText("Papel"), "ADMIN");
  expect(screen.queryByText("Docente")).toBeNull();
  await user.selectOptions(screen.getByLabelText("Status"), "false");
  expect(screen.getByText("Nenhum usuário encontrado.")).toBeTruthy();
});

it.each([true, false])("gera e copia acesso apenas no modal, criação %s", async novo => {
  const { user, enviar } = await painel();
  const copiar = vi.spyOn(navigator.clipboard, "writeText");
  if (!novo) await user.click(botao("Ações de Docente"));
  await user.click(novo ? botao("+ Novo usuário") : within(screen.getByRole("article", { name: "Docente" })).getByText("Redefinir senha"));
  const modal = within(screen.getByRole("dialog"));
  if (novo) {
    await user.type(modal.getByLabelText("Nome"), professor.nome);
    await user.type(modal.getByLabelText("E-mail"), professor.email);
  }
  await user.click(botao("Gerar senha"));
  const senhaTemporaria = (modal.getByLabelText("Senha temporária") as HTMLInputElement).value;
  expect(senhaTemporaria).toHaveLength(20);
  await user.click(modal.getByText(novo ? "Criar usuário" : "Redefinir senha", { selector: "button" }));
  expect(enviar.mock.calls[1][0]).toBe("/api/admin/usuarios" + (novo ? "" : "/2/redefinir-senha"));
  expect(JSON.parse(String(enviar.mock.calls[1][1].body))).toEqual(novo
    ? { nome: professor.nome, email: professor.email, papel: "PROFESSOR", senhaTemporaria, plano: "PADRAO", valorMensal: 39.9,
      observacaoCobranca: null, proximoVencimento: null } : { senhaTemporaria });
  await user.click(botao("Copiar acesso"));
  expect(copiar.mock.calls[0][0]).toContain(professor.email);
  expect(copiar.mock.calls[0][0]).toContain(senhaTemporaria);
  await user.click(botao("Fechar"));
  expect(document.body.textContent).not.toContain(senhaTemporaria);
});

it("confirma cada mudança de status e respeita cancelamento", async () => {
  const { user, enviar } = await painel();
  const linha = within(screen.getByRole("article", { name: "Docente" }));
  await user.click(botao("Ações de Docente"));
  await user.click(linha.getByText("Desativar"));
  await user.click(botao("Cancelar"));
  expect(enviar).toHaveBeenCalledTimes(1);
  for (const ativo of [false, true]) {
    const acao = ativo ? "Ativar" : "Desativar";
    await user.click(botao("Ações de Docente"));
    await user.click(linha.getByText(acao));
    await user.click(within(screen.getByRole("dialog")).getByText(acao));
    expect(enviar).toHaveBeenLastCalledWith("/api/admin/usuarios/2/status", expect.objectContaining({
      method: "PATCH", body: JSON.stringify({ ativo }),
    }));
    expect(linha.getByText(ativo ? "Ativo" : "Inativo")).toBeTruthy();
  }
});

it.each(["PROFESSOR", "ADMIN"] as const)("valida confirmação e libera %s após troca obrigatória", async papel => {
  vi.mocked(usePathname).mockReturnValue("/alterar-senha");
  const user = userEvent.setup();
  const enviar = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
  vi.stubGlobal("fetch", enviar);
  const replace = vi.fn();
  const janela = Object.create(window, { location: { value: { href: window.location.href, replace } } });
  vi.stubGlobal("window", janela);
  render(<ConfirmModalProvider><AreaPrivada conta={{ ...admin, papel, precisaTrocarSenha: true }}><Troca /></AreaPrivada></ConfirmModalProvider>);
  expect(screen.queryByRole("link")).toBeNull();
  await user.type(screen.getByLabelText("Senha atual"), "temporaria");
  await user.type(screen.getByLabelText("Nova senha"), "nova1234");
  await user.type(screen.getByLabelText("Confirmar nova senha"), "nova123");
  await user.click(botao("Salvar senha"));
  expect(screen.getByRole("alert").textContent).toContain("confirmação");
  expect(enviar).not.toHaveBeenCalled();
  await user.type(screen.getByLabelText("Confirmar nova senha"), "4");
  await user.click(botao("Salvar senha"));
  expect(enviar).toHaveBeenCalledWith("/api/auth/alterar-senha", expect.objectContaining({
    method: "POST", body: JSON.stringify({ senhaAtual: "temporaria", novaSenha: "nova1234" }),
  }));
  await waitFor(() => expect(replace).toHaveBeenCalledWith((papel === "ADMIN" ? "/admin/usuarios" : "/dashboard") + "?senhaAlterada=1"));
});

it("troca voluntária mantém a página e confirma o sucesso", async () => {
  const { user, enviar } = await painel();
  await user.click(botao("Configurações"));
  expect(screen.getAllByRole("menuitem")).toHaveLength(1);
  expect(screen.queryByText("Suporte e contato")).toBeNull();
  await user.click(screen.getByRole("menuitem", { name: "Alterar senha" }));
  const modal = within(screen.getByRole("dialog"));
  await user.type(modal.getByLabelText("Senha atual"), "anterior");
  await user.type(modal.getByLabelText("Nova senha"), "substituta");
  await user.type(modal.getByLabelText("Confirmar nova senha"), "substituta");
  await user.click(botao("Salvar senha"));
  expect(enviar).toHaveBeenLastCalledWith("/api/auth/alterar-senha", expect.objectContaining({ method: "POST" }));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(screen.getByText("Senha alterada com sucesso.")).toBeTruthy();
  expect(screen.getByText("Docente")).toBeTruthy();
});

it("exibe as rotas pedagógicas somente no cabeçalho do professor", () => {
  vi.mocked(usePathname).mockReturnValue("/dashboard");
  render(<ConfirmModalProvider><AreaPrivada conta={{ ...professor, precisaTrocarSenha: false }}>
    <p>Painel</p>
  </AreaPrivada></ConfirmModalProvider>);
  expect(screen.getAllByRole("link").map(a => a.textContent?.trim())).toEqual(["Início", "Agenda", "Alunos"]);
  expect(screen.getByText("Docente")).toBeTruthy();
  expect(botao("Configurações e suporte").getAttribute("aria-expanded")).toBe("false");
});

function cabecalho() {
  vi.mocked(usePathname).mockReturnValue("/agenda");
  const user = userEvent.setup();
  render(<ConfirmModalProvider><AreaPrivada conta={{ ...professor, precisaTrocarSenha: false }} suporte={lerSuporte()}>
    <p>Conteúdo</p>
  </AreaPrivada></ConfirmModalProvider>);
  return { user, menu: botao("Configurações e suporte") };
}

it("fecha configurações com Escape e clique fora", async () => {
  const { user, menu } = cabecalho();
  await user.click(menu);
  expect(menu.getAttribute("aria-expanded")).toBe("true");
  expect(screen.getAllByRole("menuitem").map(item => item.textContent)).toEqual(["Alterar senha", "Suporte e contato"]);
  await user.keyboard("{ArrowDown}");
  expect(document.activeElement?.textContent).toBe("Suporte e contato");
  await user.keyboard("{Escape}");
  expect(document.activeElement).toBe(menu);
  expect(screen.queryByRole("menu")).toBeNull();
  await user.click(menu);
  await user.click(screen.getByText("Conteúdo"));
  expect(screen.queryByRole("menu")).toBeNull();
});

it("abre somente o modal escolhido e oferece contato com contexto do professor", async () => {
  vi.stubEnv("SUPPORT_CONTACT_NAME", "Equipe de teste");
  vi.stubEnv("SUPPORT_HOURS", "Dias úteis");
  vi.stubEnv("SUPPORT_WHATSAPP", "5514999999999");
  vi.stubEnv("SUPPORT_EMAIL", "ajuda@example.invalid");
  const { user, menu } = cabecalho();
  const copiar = vi.spyOn(navigator.clipboard, "writeText");
  await user.click(menu);
  await user.click(screen.getByRole("menuitem", { name: "Alterar senha" }));
  expect(screen.queryByRole("menu")).toBeNull();
  expect(within(screen.getByRole("dialog")).getByLabelText("Senha atual")).toBeTruthy();
  await user.keyboard("{Escape}");
  expect(document.activeElement).toBe(menu);
  await user.click(menu);
  await user.click(screen.getByRole("menuitem", { name: "Suporte e contato" }));
  expect(screen.queryByRole("menu")).toBeNull();
  const modal = within(screen.getByRole("dialog"));
  expect(modal.getByText("Equipe de teste")).toBeTruthy();
  expect(modal.getByText("Atendimento: Dias úteis")).toBeTruthy();
  expect(modal.getByText("+55 (14) 99999-9999")).toBeTruthy();
  const link = modal.getByRole("link", { name: "Chamar no WhatsApp" }) as HTMLAnchorElement;
  expect(link.target).toBe("_blank");
  expect(link.rel).toBe("noopener noreferrer");
  const url = new URL(link.href);
  expect(url.origin + url.pathname).toBe("https://wa.me/5514999999999");
  expect(url.searchParams.get("text")).toBe("Olá! Sou Docente (b@example.invalid) e preciso de ajuda no Teacher Hub (tela: /agenda).");
  expect(modal.getByRole("link", { name: "Enviar e-mail" }).getAttribute("href"))
    .toBe("mailto:ajuda@example.invalid?subject=Suporte%20Teacher%20Hub");
  await user.click(botao("Copiar e-mail"));
  expect(copiar).toHaveBeenCalledWith("ajuda@example.invalid");
  expect(botao("Copiado!")).toBeTruthy();
  expect(modal.getByRole("status").textContent).toContain("E-mail copiado.");
});

it.each(["", "invalido"])("omite links sem canais válidos (%s)", async valor => {
  for (const chave of ["SUPPORT_CONTACT_NAME", "SUPPORT_HOURS"]) vi.stubEnv(chave, "");
  vi.stubEnv("SUPPORT_WHATSAPP", valor);
  vi.stubEnv("SUPPORT_EMAIL", valor);
  const { user, menu } = cabecalho();
  await user.click(menu);
  await user.click(screen.getByRole("menuitem", { name: "Suporte e contato" }));
  const modal = within(screen.getByRole("dialog"));
  expect(modal.getByText("Suporte Teacher Hub")).toBeTruthy();
  expect(modal.getByText(/ainda não estão disponíveis/)).toBeTruthy();
  expect(modal.queryByRole("link")).toBeNull();
});

it("respeita o mínimo e o limite em bytes", () => {
  expect(senhaValida("😀".repeat(4))).toBe(false);
  expect(senhaValida("😀".repeat(8))).toBe(true);
  expect(senhaValida("curta")).toBe(false);
  expect(senhaValida("á".repeat(36))).toBe(true);
  expect(senhaValida("á".repeat(37))).toBe(false);
});

it("permite cancelar a reversão e envia apenas o identificador confirmado", async () => {
  const { user, enviar } = await painel({ pagamentoId: "pagamento-teste", vencimentoAnterior: null });
  for (const acao of ["Cancelar", "Desfazer pagamento"]) {
    await user.click(botao("Ações de Docente"));
    await user.click(botao("Desfazer pagamento"));
    expect(screen.getByText(/ficará sem vencimento/)).toBeTruthy();
    expect(enviar).toHaveBeenCalledTimes(1);
    await user.click(botao(acao));
  }
  expect(enviar).toHaveBeenCalledWith("/api/admin/usuarios/2/desfazer-pagamento", expect.objectContaining({
    method: "POST", body: JSON.stringify({ pagamentoId: "pagamento-teste" }),
  }));
  expect(await screen.findByText("Pagamento desfeito.")).toBeTruthy();
});

it("filtra a cobrança, edita plano e confirma a data do pagamento", async () => {
  const { user, enviar } = await painel();
  await user.selectOptions(screen.getByLabelText("Cobrança"), "EM_ATRASO");
  expect(screen.getAllByRole("article")).toHaveLength(1);
  await user.click(botao("Assinatura"));
  await user.selectOptions(screen.getByLabelText("Plano"), "FUNDADOR");
  await user.click(botao("Salvar assinatura"));
  expect(enviar.mock.calls[1][0]).toBe("/api/admin/usuarios/2/assinatura");
  expect(JSON.parse(String(enviar.mock.calls[1][1].body))).toMatchObject({ plano: "FUNDADOR", valorMensal: 29.9 });
  await user.click(botao("Ações de Docente"));
  expect(botao("Editar assinatura")).toBeTruthy();
  expect(screen.queryByText("Desfazer pagamento")).toBeNull();
  await user.click(botao("Registrar pagamento"));
  expect(screen.getByText(/28\/02\/2027/)).toBeTruthy();
  await user.click(botao("Confirmar pagamento"));
  expect(enviar.mock.calls.some(([url, op]) => url.endsWith("/registrar-pagamento") &&
    op.method === "POST" && JSON.parse(String(op.body)).proximoVencimento === "2027-02-28")).toBe(true);
});
