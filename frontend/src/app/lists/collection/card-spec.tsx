"use client";

import type { CardExtraProps, CardSpec } from "../shared/card-spec";
import { AuthorField } from "./author-field";
import { GroupPicker } from "./group-picker";
import { LinkTools } from "./link-tools";
import { PageField } from "./page-field";
import { StatusPicker } from "./status-picker";

function Before({ item, list, color }: CardExtraProps) {
  return (
    <div className="space-y-3">
      {(list.style === "quotes" || list.style === "stages") && <AuthorField item={item} />}
      {list.style === "stages" && <StatusPicker item={item} color={color} />}
      {list.style === "stages" && item.status === "busy" && <PageField item={item} />}
      {list.style === "plain" && <StatusPicker item={item} color={color} only={["open", "done"]} />}
    </div>
  );
}

function After({ item, list }: CardExtraProps) {
  return (
    <div className="space-y-3">
      {list.style === "links" && <LinkTools item={item} />}
      {list.style !== "quotes" && list.style !== "stages" && <GroupPicker item={item} />}
    </div>
  );
}

export const collectionCardSpec: CardSpec = {
  features: { image: false, link: true, notes: true },
  Before,
  After,
};
