import { ModuleShell } from "@/components/module-shell";
import { MinorSubnav } from "./subnav";

export default function MinorLayout({ children }: { children: React.ReactNode }) {
  return (
    <ModuleShell module="minor" subnav={<MinorSubnav />}>
      {children}
    </ModuleShell>
  );
}
