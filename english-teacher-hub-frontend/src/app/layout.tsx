import type { Metadata } from "next";
import "./globals.css";
import { ConfirmModalProvider } from "@/components/ConfirmModalProvider";

export const metadata: Metadata = { title: "English Teacher Hub", robots: { index: false } };

export default function Layout({ children }: { children: React.ReactNode }) {
  return <html lang="pt-BR"><body><ConfirmModalProvider>{children}</ConfirmModalProvider></body></html>;
}
