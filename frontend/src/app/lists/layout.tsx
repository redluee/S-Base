import { ModuleShell } from "@/components/module-shell";

export default function ListsLayout({ children }: { children: React.ReactNode }) {
  return <ModuleShell module="lists">{children}</ModuleShell>;
}
