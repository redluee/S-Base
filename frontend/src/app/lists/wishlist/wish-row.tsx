"use client";

import { Gift } from "lucide-react";
import { wishPrice } from "@backend/shared/lists";
import type { ListGroup, ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { Photo } from "../shared/fields/photo";
import { ItemRow } from "../shared/item-row";
import { displayTitle, domainOf } from "../shared/parsers";
import { formatRange } from "../shared/price";
import { chosenOption } from "./wishlist-options";

interface Props {
  item: ListItem;
  color: string;
  group: ListGroup | undefined;
  showPerson: boolean;
  done?: boolean;
}

export function WishRow({ item, color, group, showPerson, done = false }: Props) {
  const { actions } = useLists();
  const ui = useListsUi();
  const title = displayTitle(item);
  const range = wishPrice(item);
  const chosen = chosenOption(item.options);
  const count = item.options.length;
  const meta = [
    domainOf(item.url),
    showPerson ? group?.name : null,
    chosen ? t("lists.wishlist.chosenMeta", { title: chosen.title }) : count > 0 ? t("lists.wishlist.options", { count: String(count) }) : null,
  ].filter((part): part is string => Boolean(part));
  return (
    <ItemRow
      title={title}
      color={color}
      checked={done}
      mode={done ? "toggle" : "collapse"}
      onOpen={(origin) => ui.openItem(item.id, origin)}
      onComplete={() => (done ? actions.reopen(item.id) : actions.complete(item.id))}
      onDelete={() => actions.remove("items", item.id)}
    >
      <span className="flex min-w-0 items-center gap-3">
        {item.imageUrl ? (
          <Photo url={item.imageUrl} className="size-11 shrink-0 rounded-lg" />
        ) : (
          <span
            aria-hidden="true"
            className="flex size-11 shrink-0 items-center justify-center rounded-lg bg-foreground/[0.05]"
            style={{ color }}
          >
            <Gift className="size-5" />
          </span>
        )}
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="truncate text-[15px] leading-snug text-foreground">{title}</span>
          {meta.length > 0 && <span className="truncate text-xs text-muted-foreground">{meta.join(" · ")}</span>}
        </span>
        {range && <span className="shrink-0 text-sm text-foreground tabular-nums">{formatRange(range)}</span>}
      </span>
    </ItemRow>
  );
}
