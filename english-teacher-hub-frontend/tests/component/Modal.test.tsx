// @vitest-environment jsdom
import { useState } from "react";
import { afterEach, beforeAll, expect, it, vi } from "vitest";
import { cleanup, render, screen, within, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ConfirmModalProvider, useConfirm } from "@/components/ConfirmModalProvider";
import { Drawer } from "@/components/Modal";
import { Sair } from "@/components/Sair";

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  document.body.style.paddingRight = "";
});

function Pilha({ resultado }: { resultado: (aceito: boolean) => void }) {
  const confirmar = useConfirm();
  const [aberto, abrir] = useState(false);
  return <>
    <button onClick={() => abrir(true)}>Abrir</button>
    {aberto && <Drawer tituloId="teste" saindo={false} onClose={() => abrir(false)}>
      <h2 id="teste">Painel</h2>
      <button onClick={async () => resultado(await confirmar({
        title: "Continuar?", description: "Confira os dados.", confirmLabel: "Sim", cancelLabel: "Não",
      }))}>Revisar</button>
    </Drawer>}
  </>;
}

it.each(["Sim", "Não", "Escape", "Fundo"])("resolve %s e preserva o painel, foco e scroll", async escolha => {
  const user = userEvent.setup();
  const resultado = vi.fn();
  vi.stubGlobal("CSS", { supports: () => true });
  document.body.style.paddingRight = "7px";
  render(<ConfirmModalProvider><Pilha resultado={resultado} /></ConfirmModalProvider>);
  const origem = screen.getByText("Abrir");
  await user.click(origem);
  const revisar = screen.getByText("Revisar");
  await user.click(revisar);
  const topo = screen.getByRole("dialog", { name: "Continuar?" });
  expect(topo.parentNode).toBe(document.body);
  expect(screen.getAllByRole("dialog")).toHaveLength(2);
  expect(document.activeElement).toBe(screen.getByText("Não"));
  if (escolha === "Escape") await user.keyboard("{Escape}");
  else await user.click(escolha === "Fundo" ? topo : screen.getByText(escolha));
  expect(resultado).toHaveBeenCalledExactlyOnceWith(escolha === "Sim");
  expect(document.activeElement).toBe(revisar);
  expect(document.body.style.overflow).toBe("hidden");
  expect(document.body.style.paddingRight).toBe("7px");
  await user.keyboard("{Escape}");
  expect(document.activeElement).toBe(origem);
  expect(document.body.style.overflow).toBe("");
  expect(document.documentElement.style.overflow).toBe("");
});

it("mantém o diálogo e o bloqueio até o fim da saída", async () => {
  vi.stubGlobal("matchMedia", () => ({ matches: true }));
  const user = userEvent.setup();
  render(<ConfirmModalProvider><Sair /></ConfirmModalProvider>);
  await user.click(screen.getByText("Sair"));
  const janela = screen.getByRole("dialog");
  await user.click(screen.getByText("Cancelar"));
  expect(janela.dataset.saindo).toBe("true");
  expect(document.body.style.overflow).toBe("hidden");
  await waitFor(() => expect(janela.isConnected).toBe(false));
  expect(document.body.style.overflow).toBe("");
});

it("cancelar mantém a sessão e confirmar envia somente um logout enquanto aguarda", async () => {
  const user = userEvent.setup();
  const enviar = vi.fn(() => new Promise<Response>(() => {}));
  vi.stubGlobal("fetch", enviar);
  render(<ConfirmModalProvider><Sair /></ConfirmModalProvider>);
  const sair = screen.getByText("Sair");
  await user.click(sair);
  await user.click(screen.getByText("Cancelar"));
  expect(enviar).not.toHaveBeenCalled();
  await user.click(sair);
  await user.click(within(screen.getByRole("dialog")).getByText("Sair"));
  await user.click(sair);
  expect(enviar).toHaveBeenCalledExactlyOnceWith("/api/auth/logout", expect.objectContaining({ method: "POST" }));
  expect(screen.queryByRole("dialog")).toBeNull();
});

it("compensa uma única vez sem suporte a calha e restaura o estilo anterior", async () => {
  const user = userEvent.setup();
  vi.stubGlobal("CSS", { supports: () => false });
  const largura = vi.spyOn(document.documentElement, "clientWidth", "get").mockReturnValue(window.innerWidth - 15);
  document.body.style.paddingRight = "3px";
  try {
    render(<ConfirmModalProvider><Pilha resultado={vi.fn()} /></ConfirmModalProvider>);
    await user.click(screen.getByText("Abrir"));
    expect(document.body.style.paddingRight).toBe("18px");
    await user.click(screen.getByText("Revisar"));
    expect(document.body.style.paddingRight).toBe("18px");
    await user.keyboard("{Escape}");
    expect(document.body.style.paddingRight).toBe("18px");
    await user.keyboard("{Escape}");
    expect(document.body.style.paddingRight).toBe("3px");
  } finally {
    largura.mockRestore();
  }
});
