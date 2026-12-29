import { ModuleShell } from "@/components/module-shell";
import { CashflowNav } from "./nav";
import { ToastProvider } from "./toast";

export default function CashflowLayout({ children }: { children: React.ReactNode }) {
  return (
    <div data-cashflow="" data-fin="" className="min-h-screen bg-fin-bg text-fin-fg">
      <ModuleShell module="cashflow">
        <ToastProvider>{children}</ToastProvider>
        <CashflowNav />
      </ModuleShell>
    </div>
  );
}
