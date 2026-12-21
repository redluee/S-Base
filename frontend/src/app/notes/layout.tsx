import { ModuleShell } from "@/components/module-shell";

export default function NotesLayout({ children }: { children: React.ReactNode }) {
  return <ModuleShell module="notes">{children}</ModuleShell>;
}
