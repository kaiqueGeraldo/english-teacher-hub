// @vitest-environment jsdom
import { afterEach, expect, it } from "vitest";
import { cleanup, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Login } from "@/screens/Login";

afterEach(cleanup);

it("preserva a senha ao alternar a visibilidade sem enviar o formulário", async () => {
  const user = userEvent.setup();
  render(<Login />);
  const senha = screen.getByLabelText<HTMLInputElement>("Senha");
  expect(senha.placeholder).toBe("Digite sua senha");
  expect(senha.type).toBe("password");
  expect(senha.autocomplete).toBe("current-password");
  await user.type(senha, "valor de teste");
  await user.click(screen.getByRole("button", { name: "Mostrar senha" }));
  expect(senha.type).toBe("text");
  await user.click(screen.getByRole("button", { name: "Ocultar senha" }));
  expect(senha.type).toBe("password");
  expect(senha.value).toBe("valor de teste");
});

it("informa a expiração da sessão no formulário de login", () => {
  render(<Login motivo="sessao" />);
  expect(screen.getByRole("alert").textContent).toContain("Sua sessão expirou");
});
