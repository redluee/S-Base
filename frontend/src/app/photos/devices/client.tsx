"use client";

import { useCallback, useEffect } from "react";
import type { PhotoDevice, PhotoStatus } from "@backend/types/photos";
import { ActionErrorScope } from "@/components/ui/action-error";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { Button } from "@/components/ui/button";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { PairingCard } from "./pairing-card";
import { ServerStatus } from "./server-status";
import { PageTitle } from "../shared/states";

const REFRESH_MS = 5000;

const moment = (iso: string) => new Date(iso).toLocaleString("nl-NL", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

export function DevicesClient({ initialDevices, initialStatus }: { initialDevices: PhotoDevice[] | null; initialStatus: PhotoStatus | null }) {
  const [devices, setDevices] = useServerState(initialDevices);
  const [status, setStatus] = useServerState(initialStatus);
  const actionError = useActionError();
  const { report, clear } = actionError;
  const { confirm, dialog } = useConfirm();

  const refresh = useCallback(async () => {
    try {
      const [nextDevices, nextStatus] = await Promise.all([photosApi.devices(), photosApi.status()]);
      setDevices(nextDevices);
      setStatus(nextStatus);
    } catch (err) {
      report(err, "photos.devices.loadFailed");
    }
  }, [report, setDevices, setStatus]);

  useEffect(() => {
    const timer = setInterval(refresh, REFRESH_MS);
    return () => clearInterval(timer);
  }, [refresh]);

  const unlink = async (device: PhotoDevice) => {
    if (!(await confirm(t("photos.devices.unlinkTitle", { name: device.name }), { description: t("photos.devices.unlinkHint"), confirmLabel: t("photos.devices.unlink") }))) return;
    clear();
    try {
      await photosApi.removeDevice(device.id);
      await refresh();
    } catch (err) {
      report(err, "photos.devices.unlinkFailed");
    }
  };

  return (
    <ActionErrorScope state={actionError} className="mx-auto flex w-full max-w-3xl flex-col gap-6 py-4">
      <PageTitle>{t("photos.devices.title")}</PageTitle>
      <PairingCard />
      <section className="flex flex-col gap-2">
        <h2 className="text-base font-semibold">{t("photos.devices.linked")}</h2>
        {devices?.length === 0 && <p className="text-sm text-muted-foreground">{t("photos.devices.none")}</p>}
        <ul className="flex flex-col">
          {devices?.map((device) => (
            <li key={device.id} className="flex items-center justify-between gap-3 border-t border-border py-2">
              <div className="min-w-0">
                <p className="truncate text-sm font-medium">{device.name}</p>
                <p className="text-xs text-muted-foreground">
                  {device.lastSeenAt ? t("photos.devices.lastSeen", { when: moment(device.lastSeenAt) }) : t("photos.devices.neverSeen")}
                </p>
              </div>
              <Button variant="destructive" className="min-h-11 px-4" onClick={() => unlink(device)}>
                {t("photos.devices.unlink")}
              </Button>
            </li>
          ))}
        </ul>
      </section>
      {status && <ServerStatus status={status} onRetried={refresh} />}
      <section className="flex flex-col gap-2 text-sm text-pretty text-muted-foreground">
        <h2 className="text-base font-semibold text-foreground">{t("photos.devices.installTitle")}</h2>
        <p>{t("photos.devices.install")}</p>
      </section>
      {dialog}
    </ActionErrorScope>
  );
}
