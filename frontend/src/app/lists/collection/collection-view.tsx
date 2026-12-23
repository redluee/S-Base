"use client";

import type { SList } from "@backend/types/lists";
import { LinksView } from "./links-view";
import { PlainView } from "./plain-view";
import { QuotesView } from "./quotes-view";
import { StagesView } from "./stages-view";

export function CollectionView({ list }: { list: SList }) {
  switch (list.style) {
    case "quotes":
      return <QuotesView list={list} />;
    case "stages":
      return <StagesView list={list} />;
    case "links":
      return <LinksView list={list} />;
    default:
      return <PlainView list={list} />;
  }
}
