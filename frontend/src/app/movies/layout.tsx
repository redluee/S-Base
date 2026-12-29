import { ModuleShell } from "@/components/module-shell";

export default function MoviesLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-screen bg-mov-bg">
      <ModuleShell module="movies">
        <div data-mov="" className="overflow-x-clip font-mov-sans text-mov-fg">
          {children}
        </div>
      </ModuleShell>
    </div>
  );
}
