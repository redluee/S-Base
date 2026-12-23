"use client";

import type { ListKind } from "@backend/shared/lists";
import type { SList } from "@backend/types/lists";
import type { CardSpec } from "./shared/card-spec";
import { checklistCardSpec } from "./checklist/card-spec";
import { ChecklistView } from "./checklist/checklist-view";
import { collectionCardSpec } from "./collection/card-spec";
import { CollectionView } from "./collection/collection-view";
import { wishlistCardSpec } from "./wishlist/card-spec";
import { WishlistView } from "./wishlist/wishlist-view";

export function ListView({ list }: { list: SList }) {
  if (list.kind === "wishlist") return <WishlistView list={list} />;
  if (list.kind === "checklist") return <ChecklistView list={list} />;
  return <CollectionView list={list} />;
}

export function cardSpecFor(kind: ListKind): CardSpec {
  if (kind === "wishlist") return wishlistCardSpec;
  if (kind === "checklist") return checklistCardSpec;
  return collectionCardSpec;
}
