import type { RunSnapshotGroup } from "../../types/lists";
import type { GroupRow, ItemRow } from "./lists-records";

export function buildRunSnapshot(
  groups: GroupRow[],
  items: ItemRow[],
  checkedItemIds: Set<string>,
): RunSnapshotGroup[] {
  const byPosition = <T extends { position: number }>(rows: T[]) => [...rows].sort((a, b) => a.position - b.position);
  const knownGroups = new Set(groups.map((group) => group.id));
  const sections: { name: string | null; id: string | null }[] = [
    { name: null, id: null },
    ...byPosition(groups).map((group) => ({ name: group.name, id: group.id })),
  ];
  return sections.flatMap((section) => {
    const rows = byPosition(
      items.filter((item) =>
        section.id === null ? item.groupId === null || !knownGroups.has(item.groupId) : item.groupId === section.id,
      ),
    );
    if (rows.length === 0) return [];
    return [
      { name: section.name, items: rows.map((row) => ({ title: row.title, checked: checkedItemIds.has(row.id) })) },
    ];
  });
}
