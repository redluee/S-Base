import { ModuleShell } from "@/components/module-shell";
import { CashflowNav, CashflowSidebar } from "./nav";
import { ToastProvider } from "./toast";

export default function CashflowLayout({ children }: { children: React.ReactNode }) {
  return (
    <div data-cashflow="" data-fin="" className="min-h-screen bg-fin-bg text-fin-fg">
      <ModuleShell module="cashflow">
        <ToastProvider>
          <div className="mx-auto max-w-[1440px] lg:flex lg:gap-6 lg:px-6 lg:pt-6 xl:gap-8 xl:px-8">
            <CashflowSidebar />
            <div className="min-w-0 flex-1">{children}</div>
          </div>
        </ToastProvider>
        <CashflowNav />
      </ModuleShell>
    </div>
  );
}
