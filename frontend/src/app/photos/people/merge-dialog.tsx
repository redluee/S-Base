"use client";

import { useState } from "react";
import type { PhotoPerson } from "@backend/types/photos";
import { Input } from "@/components/ui/input";
import { t } from "@/lib/lang";
import { SheetDialog } from "../shared/sheet-dialog";
import { matchPeople } from "./people-logic";
import { FaceImage } from "./person-card";

export function MergeDialog({ person, people, onClose, onPick }: { person: PhotoPerson; people: PhotoPerson[]; onClose: () => void; onPick: (other: PhotoPerson) => void }) {
  const [query, setQuery] = useState("");
  const others = matchPeople(people, query).filter((other) => other.id !== person.id);
  return (
    <SheetDialog title={t("photos.people.mergeWith")} onClose={onClose}>
      <Input value={query} onChange={(event) => setQuery(event.target.value)} aria-label={t("photos.people.name")} placeholder={t("photos.people.name")} className="mb-2 h-11 text-base" />
      {others.length === 0 && <p className="py-3 text-sm text-muted-foreground">{t("photos.people.noOthers")}</p>}
      <ul>
        {others.map((other) => (
          <li key={other.id} className="border-t border-border">
            <button type="button" onClick={() => onPick(other)} className="flex min-h-14 w-full items-center gap-3 py-2 text-left hover:bg-white/5">
              <FaceImage faceId={other.faceId} className="w-11 shrink-0 rounded-full" />
              <span className="text-sm font-medium">{other.name}</span>
            </button>
          </li>
        ))}
      </ul>
    </SheetDialog>
  );
}
