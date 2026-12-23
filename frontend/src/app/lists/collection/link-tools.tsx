"use client";

import { ExternalLink } from "lucide-react";
import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { CopyButton } from "@/components/motion/copy-button";
import { useCopy } from "@/components/motion/use-copy";
import { pillButton } from "../shared/list-theme";
import { domainOf } from "../shared/parsers";

export function LinkTools({ item }: { item: ListItem }) {
  const { state, copy } = useCopy();
  if (!item.url) return <p className="text-sm text-muted-foreground">{t("lists.collection.links.noLinkHint")}</p>;
  const domain = domainOf(item.url) ?? item.url;
  return (
    <div className="flex flex-wrap items-center gap-2">
      <a href={item.url} target="_blank" rel="noopener noreferrer" className={pillButton}>
        <ExternalLink className="size-4" aria-hidden="true" />
        {t("lists.collection.links.openDomain", { domain })}
      </a>
      <CopyButton state={state} label={t("lists.collection.links.copyShort")} description={t("lists.collection.links.copyLink")} onCopy={() => void copy(item.url ?? "")} />
    </div>
  );
}
