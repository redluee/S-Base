import { ModuleShell } from "@/components/module-shell";

export default function FinanceLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-screen bg-fin-bg">
      <ModuleShell module="finance">
        <div data-fin="" className="font-fin-sans text-fin-fg">{children}</div>
      </ModuleShell>
    </div>
  );
}
