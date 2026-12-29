"use client";

import { ArrowLeft, UserRound } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import type { PhotoPerson } from "@backend/types/photos";
import { ActionErrorScope } from "@/components/ui/action-error";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { AssetBrowser } from "../search/asset-browser";
import { showToast } from "../shared/toast";
import { usePhotoPages } from "../shared/use-photo-pages";
import { useSelection } from "../shared/use-selection";
import { PersonSettings } from "./person-settings";

export function PersonClient({ id }: { id: string }) {
  const [people, setPeople] = useState<PhotoPerson[] | null>(null);
  const pages = usePhotoPages((cursor) => photosApi.assets({ personId: id, cursor }));
  const selection = useSelection();
  const actionError = useActionError();
  const { report, clear } = actionError;

  const load = useCallback(async () => {
    try {
      const [shown, all] = await Promise.all([photosApi.people(), photosApi.people(true)]);
      setPeople([...new Map([...shown, ...all].map((person) => [person.id, person])).values()]);
    } catch (err) {
      report(err, "photos.people.loadFailed");
    }
  }, [report]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const person = people?.find((candidate) => candidate.id === id);

  const setAsCover = async (ids: string[]) => {
    clear();
    try {
      const detail = await photosApi.asset(ids[0]);
      const face = detail.faces.find((candidate) => candidate.person?.id === id);
      if (!face) return showToast(t("photos.people.noFaceThere"));
      await photosApi.updatePerson(id, { coverFaceId: face.id });
      selection.clear();
      await load();
      showToast(t("photos.people.coverSaved"));
    } catch (err) {
      report(err, "photos.people.saveFailed");
    }
  };

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-4 py-4">
      <Link href="/photos/people" className="flex min-h-11 items-center gap-2 self-start text-sm text-muted-foreground hover:text-foreground">
        <ArrowLeft className="size-4" />
        {t("photos.people.back")}
      </Link>
      <InlineAlert>{pages.error}</InlineAlert>
      {people && !person && <p className="text-sm">{t("photos.people.gone")}</p>}
      {person && <PersonSettings key={person.id} person={person} people={people!} onChanged={load} />}
      {!pages.loading && pages.assets.length === 0 && !pages.error && <p className="text-sm text-muted-foreground">{t("photos.people.noPhotos")}</p>}
      <AssetBrowser
        pages={pages}
        selection={selection}
        actions={{
          extra: selection.count === 1 ? [{ key: "cover", label: t("photos.people.useAsCover"), icon: <UserRound className="size-5" />, onRun: (ids) => void setAsCover(ids) }] : [],
        }}
      />
    </ActionErrorScope>
  );
}
