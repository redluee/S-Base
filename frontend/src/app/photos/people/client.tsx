"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import type { PhotoPerson, PhotoStatus } from "@backend/types/photos";
import { jobCount } from "@/app/photos/devices/pairing";
import { ActionErrorScope } from "@/components/ui/action-error";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { useActionError } from "@/lib/use-action-error";
import { FaceReview } from "./face-review";
import { groupPeople } from "./people-logic";
import { PersonCard } from "./person-card";
import { PageTitle } from "../shared/states";

export function PeopleClient({ initial, status }: { initial: PhotoPerson[] | null; status: PhotoStatus | null }) {
  const [people, setPeople] = useServerState(initial);
  const [hidden, setHidden] = useState<PhotoPerson[] | null>(null);
  const actionError = useActionError();
  const { report, clear } = actionError;

  const reload = useCallback(async () => {
    try {
      setPeople(await photosApi.people());
    } catch (err) {
      report(err, "photos.people.loadFailed");
    }
  }, [report, setPeople]);

  useEffect(() => {
    if (!initial) void Promise.resolve().then(reload);
  }, [initial, reload]);

  const showHidden = async () => {
    clear();
    try {
      setHidden((await photosApi.people(true)).filter((person) => person.hidden));
    } catch (err) {
      report(err, "photos.people.loadFailed");
    }
  };

  const { named, unnamed } = groupPeople((people ?? []).filter((person) => !person.hidden));
  const busy = status ? jobCount(status, ["queued", "running"], ["derive", "faces"]) : 0;
  const empty = people?.length === 0;

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-6 py-4">
      <PageTitle>{t("photos.people.title")}</PageTitle>
      {busy > 0 && (
        <p role="status" className="text-sm text-pretty text-muted-foreground">
          {t("photos.people.processing", { count: busy.toLocaleString("nl-NL") })}
        </p>
      )}
      <FaceReview onAnswered={reload} />
      {empty && (
        <p className="max-w-prose text-sm text-pretty text-muted-foreground">
          {t(busy > 0 ? "photos.people.emptyBusy" : status && !status.workerSeenAt ? "photos.people.emptyNoWorker" : "photos.people.empty")}
        </p>
      )}
      <ul className="grid grid-cols-3 gap-x-3 gap-y-5 sm:grid-cols-4 md:grid-cols-6 lg:grid-cols-8">
        {named.map((person) => (
          <PersonCard key={person.id} person={person} />
        ))}
      </ul>
      {unnamed.length > 0 && (
        <section className="flex flex-col gap-3">
          <h2 className="text-base font-semibold">{t("photos.people.unnamed")}</h2>
          <ul className="grid grid-cols-3 gap-x-3 gap-y-5 sm:grid-cols-4 md:grid-cols-6 lg:grid-cols-8">
            {unnamed.map((person) => (
              <PersonCard key={person.id} person={person} />
            ))}
          </ul>
        </section>
      )}
      {!empty && (
        <section className="flex flex-col gap-3">
          {hidden === null ? (
            <button type="button" onClick={showHidden} className="min-h-11 self-start text-sm text-muted-foreground underline underline-offset-4">
              {t("photos.people.showHidden")}
            </button>
          ) : hidden.length === 0 ? (
            <p className="text-sm text-muted-foreground">{t("photos.people.noHidden")}</p>
          ) : (
            <>
              <h2 className="text-base font-semibold">{t("photos.people.hidden")}</h2>
              <ul className="grid grid-cols-3 gap-x-3 gap-y-5 opacity-70 sm:grid-cols-4 md:grid-cols-6 lg:grid-cols-8">
                {hidden.map((person) => (
                  <PersonCard key={person.id} person={person} />
                ))}
              </ul>
            </>
          )}
        </section>
      )}
      <Link href="/photos/devices" className="flex min-h-11 items-center self-start text-sm text-muted-foreground underline underline-offset-4">
        {t("photos.people.serverLink")}
      </Link>
    </ActionErrorScope>
  );
}
