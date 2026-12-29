import { ModuleShell } from "@/components/module-shell";
import { CashflowSubnav } from "./subnav";
import { ToastProvider } from "./toast";

export default function CashflowLayout({ children }: { children: React.ReactNode }) {
  return (
    <ModuleShell module="cashflow" subnav={<CashflowSubnav />}>
      <ToastProvider>{children}</ToastProvider>
    </ModuleShell>
  );
}
