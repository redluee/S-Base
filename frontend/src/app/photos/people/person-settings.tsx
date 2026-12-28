"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import type { PhotoPerson } from "@backend/types/photos";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { showToast } from "../shared/toast";
import { MergeDialog } from "./merge-dialog";
import { sameName } from "./people-logic";
import { FaceImage } from "./person-card";

export function PersonSettings({ person, people, onChanged }: { person: PhotoPerson; people: PhotoPerson[]; onChanged: () => Promise<void> }) {
  const router = useRouter();
  const [name, setName] = useState(person.name ?? "");
  const [merging, setMerging] = useState(false);
  const [busy, setBusy] = useState(false);
  const { error, report, clear } = useActionError();
  const { confirm, dialog } = useConfirm();

  const run = async (work: () => Promise<void>) => {
    setBusy(true);
    clear();
    try {
      await work();
    } catch (err) {
      report(err, "photos.people.saveFailed");
    } finally {
      setBusy(false);
    }
  };

  /** The other person stays; this one's faces move over. */
  const mergeInto = async (other: PhotoPerson) => {
    const title = t("photos.people.mergeTitle", { name: other.name ?? t("photos.people.who") });
    if (!(await confirm(title, { description: t("photos.people.mergeHint"), confirmLabel: t("photos.people.merge") }))) return;
    setMerging(false);
    await run(async () => {
      await photosApi.mergePeople(other.id, person.id);
      router.replace(`/photos/people/${other.id}`);
    });
  };

  const save = async (event: FormEvent) => {
    event.preventDefault();
    const typed = name.trim();
    if (!typed) return;
    const twin = people.find((other) => other.id !== person.id && sameName(other.name, typed));
    if (twin) return mergeInto(twin);
    await run(async () => {
      await photosApi.updatePerson(person.id, { name: typed });
      await onChanged();
      showToast(t("photos.people.nameSaved"));
    });
  };

  const toggleHidden = () =>
    run(async () => {
      await photosApi.updatePerson(person.id, { hidden: !person.hidden });
      await onChanged();
    });

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-center gap-4">
        <FaceImage faceId={person.faceId} className="w-24 shrink-0 rounded-full sm:w-28" />
        <h1 className="min-w-0 font-display text-3xl break-words sm:text-5xl">{person.name ?? t("photos.people.who")}</h1>
      </div>
      <form onSubmit={save} className="flex max-w-md items-end gap-2">
        <Label className="flex min-w-0 flex-1 flex-col items-start gap-1.5 text-muted-foreground">
          {t("photos.people.name")}
          <Input value={name} onChange={(event) => setName(event.target.value)} maxLength={100} autoComplete="off" autoFocus={!person.name} className="h-11 text-base text-foreground" />
        </Label>
        <Button type="submit" disabled={busy || !name.trim() || name.trim() === person.name} className="min-h-11 bg-brand px-4 text-zinc-950 hover:bg-brand-hover">
          {t("photos.save")}
        </Button>
      </form>
      <InlineAlert>{error}</InlineAlert>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" disabled={busy} className="min-h-11 px-4" onClick={() => setMerging(true)}>
          {t("photos.people.merge")}
        </Button>
        <Button variant="outline" disabled={busy} className="min-h-11 px-4" onClick={toggleHidden}>
          {t(person.hidden ? "photos.people.unhide" : "photos.people.hide")}
        </Button>
      </div>
      <p className="text-xs text-muted-foreground">{t("photos.people.coverHint")}</p>
      {merging && <MergeDialog person={person} people={people} onClose={() => setMerging(false)} onPick={(other) => void mergeInto(other)} />}
      {dialog}
    </div>
  );
}
