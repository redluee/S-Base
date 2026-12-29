import { normalizeSearchString } from "@backend/shared/search";
import { t } from "@/lib/lang";
import { type AppModule, canOpen, MODULES, moduleById, type ModuleId } from "@/lib/modules";

export interface Command {
  id: string;
  module: AppModule;
  label: string;
  hint: string;
  href: string;
  external: boolean;
}

const SHORTCUTS: { module: ModuleId; key: string; href: string }[] = [
  { module: "finance", key: "subscriptions", href: "/finance/subscriptions" },
  { module: "workout", key: "workoutHistory", href: "/workouts/history" },
  { module: "workout", key: "body", href: "/workouts/body" },
  { module: "workout", key: "newTemplate", href: "/workouts/new" },
  { module: "cashflow", key: "newInvoice", href: "/cashflow/invoices/new" },
  { module: "cashflow", key: "invoices", href: "/cashflow/invoices" },
  { module: "cashflow", key: "expenses", href: "/cashflow/expenses" },
  { module: "cashflow", key: "clients", href: "/cashflow/clients" },
  { module: "recipes", key: "newRecipe", href: "/recipes/new" },
  { module: "recipes", key: "wines", href: "/recipes/wines" },
  { module: "recipes", key: "newWine", href: "/recipes/wines/new" },
  { module: "minor", key: "stories", href: "/minor/stories" },
  { module: "minor", key: "sprints", href: "/minor/sprints" },
  { module: "minor", key: "peerHelp", href: "/minor/peer-help" },
  { module: "photos", key: "photosPeople", href: "/photos/people" },
  { module: "photos", key: "photosMap", href: "/photos/map" },
  { module: "photos", key: "photosDevices", href: "/photos/devices" },
  { module: "resume", key: "profile", href: "/resume/profile" },
  { module: "resume", key: "experience", href: "/resume/experience" },
];

/** Everything the command menu can open for this user: their modules first, then pages inside them. */
export function commandsFor(userModules: string[]): Command[] {
  const modules = MODULES.filter((module) => canOpen(module, userModules)).map((module) => ({
    id: module.id,
    module,
    label: t(module.title),
    hint: t(module.subtitle),
    href: module.href,
    external: Boolean(module.external),
  }));
  const pages = SHORTCUTS.flatMap(({ module: moduleId, key, href }) => {
    const parent = moduleById(moduleId);
    if (!canOpen(parent, userModules)) return [];
    return [{ id: href, module: parent, label: t(`dashboard.shortcut.${key}`), hint: t(parent.title), href, external: false }];
  });
  return [...modules, ...pages];
}

/** Every word must occur in the label or hint; without a query only the modules are listed. */
export function filterCommands(commands: Command[], query: string): Command[] {
  const words = query.split(/\s+/).map(normalizeSearchString).filter(Boolean);
  if (words.length === 0) return commands.filter((command) => command.id === command.module.id);
  const matches = commands.filter((command) => {
    const text = normalizeSearchString(`${command.label} ${command.hint}`);
    return words.every((word) => text.includes(word));
  });
  const startsWith = (command: Command) => normalizeSearchString(command.label).startsWith(words[0]);
  return [...matches.filter(startsWith), ...matches.filter((command) => !startsWith(command))];
}
