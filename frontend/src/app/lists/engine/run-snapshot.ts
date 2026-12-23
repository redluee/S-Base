import type { ListGroup, ListItem, ListRun, RunSnapshotGroup } from "@backend/types/lists";

export function buildRunSnapshot(
  run: Pick<ListRun, "checks">,
  groups: ListGroup[],
  items: ListItem[],
): RunSnapshotGroup[] {
  const checked = new Set(run.checks.map((check) => check.itemId));
  const byPosition = (a: { position: number }, b: { position: number }) => a.position - b.position;
  const live = new Set(groups.map((group) => group.id));
  const sections: { name: string | null; items: ListItem[] }[] = [
    { name: null, items: items.filter((item) => !item.groupId || !live.has(item.groupId)) },
    ...[...groups].sort(byPosition).map((group) => ({
      name: group.name,
      items: items.filter((item) => item.groupId === group.id),
    })),
  ];
  return sections
    .filter((section) => section.items.length > 0)
    .map((section) => ({
      name: section.name,
      items: [...section.items].sort(byPosition).map((item) => ({ title: item.title, checked: checked.has(item.id) })),
    }));
}
