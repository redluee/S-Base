"use client";

import Image from "next/image";
import { useEffect, useState, type FormEvent } from "react";
import type { PhotoFaceBox, PhotoPerson } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { photoFaceUrl, photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { matchPeople, sameName } from "./people-logic";

/** Says who a face is, inline in the details of a photo. */
export function FaceNamer({ face, onDone }: { face: PhotoFaceBox; assetId: string; onDone: () => void }) {
  const [name, setName] = useState("");
  const [people, setPeople] = useState<PhotoPerson[]>([]);
  const [busy, setBusy] = useState(false);
  const { error, report, clear } = useActionError();

  useEffect(() => {
    photosApi.people().then(setPeople).catch((err) => report(err, "photos.people.loadFailed"));
  }, [report]);

  const assign = async (body: { personId: string | null } | { name: string }) => {
    setBusy(true);
    clear();
    try {
      await photosApi.setFacePerson(face.id, body);
      onDone();
    } catch (err) {
      report(err, "photos.people.saveFailed");
      setBusy(false);
    }
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const typed = name.trim();
    if (!typed || busy) return;
    const existing = people.find((person) => sameName(person.name, typed));
    void assign(existing ? { personId: existing.id } : { name: typed });
  };

  return (
    <div className="flex flex-col gap-3 rounded-xl bg-card p-3 ring-1 ring-foreground/10">
      <div className="flex items-end gap-3">
        <Image src={photoFaceUrl(face.id)} alt="" width={64} height={64} unoptimized className="size-16 shrink-0 rounded-lg object-cover" />
        <form onSubmit={submit} className="flex min-w-0 flex-1 gap-2">
          <Label className="flex min-w-0 flex-1 flex-col items-start gap-1.5 text-muted-foreground">
            {t("photos.face.title")}
            <Input value={name} onChange={(event) => setName(event.target.value)} maxLength={100} autoComplete="off" placeholder={t("photos.people.name")} className="h-11 text-base text-foreground" />
          </Label>
          <Button type="submit" disabled={busy || !name.trim()} className="min-h-11 self-end bg-brand px-3 text-zinc-950 hover:bg-brand-hover">
            {t("photos.save")}
          </Button>
        </form>
      </div>
      <InlineAlert>{error}</InlineAlert>
      <ul className="flex max-h-40 flex-wrap gap-2 overflow-y-auto">
        {matchPeople(people, name).map((person) => (
          <li key={person.id}>
            <button type="button" disabled={busy} onClick={() => assign({ personId: person.id })} className="flex min-h-11 items-center gap-2 rounded-full border border-border py-1 pr-4 pl-1 text-sm hover:bg-white/10 disabled:opacity-50">
              {person.faceId ? <Image src={photoFaceUrl(person.faceId)} alt="" width={36} height={36} unoptimized className="size-9 rounded-full object-cover" /> : <span className="size-9 rounded-full bg-secondary" />}
              {person.name}
            </button>
          </li>
        ))}
      </ul>
      <div className="flex flex-wrap justify-between gap-2">
        <Button variant="ghost" disabled={busy} onClick={() => assign({ personId: null })} className="min-h-11 text-muted-foreground hover:bg-white/10">
          {t("photos.face.nobody")}
        </Button>
        <Button variant="ghost" onClick={onDone} className="min-h-11 text-muted-foreground hover:bg-white/10">
          {t("photos.close")}
        </Button>
      </div>
    </div>
  );
}
