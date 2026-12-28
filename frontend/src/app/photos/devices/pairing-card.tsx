"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { QrCode } from "@/app/photos/share/qr-code";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { countdown, normalizeServerAddress, pairingUri } from "./pairing";

export function PairingCard() {
  const [pairing, setPairing] = useState<{ code: string; expiresAt: string } | null>(null);
  const [address, setAddress] = useState<string | null>(null);
  const [now, setNow] = useState(0);
  const { error, report, clear } = useActionError();
  const origin = useSyncExternalStore(() => () => {}, () => window.location.origin, () => "");
  const server = normalizeServerAddress(address ?? origin);
  const expired = pairing !== null && now >= Date.parse(pairing.expiresAt);

  useEffect(() => {
    if (!pairing) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [pairing]);

  const create = async () => {
    clear();
    try {
      const next = await photosApi.createPairing();
      setNow(Date.now());
      setPairing(next);
    } catch (err) {
      report(err, "photos.devices.pairFailed");
    }
  };

  return (
    <section className="flex flex-col gap-4 rounded-2xl bg-card p-5 ring-1 ring-foreground/10">
      <p className="text-sm text-pretty text-muted-foreground">{t("photos.devices.intro")}</p>
      <InlineAlert>{error}</InlineAlert>
      {pairing && !expired && server && (
        <div className="flex flex-col items-center gap-3">
          <QrCode value={pairingUri(server, pairing.code)} label={t("photos.devices.qrLabel")} className="size-56 rounded-xl" />
          <p className="font-mono text-2xl tracking-[0.2em] select-all">{pairing.code}</p>
          <p className="text-xs text-muted-foreground tabular-nums">{t("photos.devices.expiresIn", { time: countdown(pairing.expiresAt, now) })}</p>
        </div>
      )}
      {expired && <p role="status" className="text-sm">{t("photos.devices.expired")}</p>}
      {pairing && (
        <Label className="flex flex-col items-start gap-2 text-muted-foreground">
          {t("photos.devices.address")}
          <Input type="url" value={address ?? origin} onChange={(event) => setAddress(event.target.value)} autoCapitalize="none" autoCorrect="off" className="h-11 text-base text-foreground" />
          <span className="text-xs text-pretty">{t(server ? "photos.devices.addressHint" : "photos.devices.addressInvalid")}</span>
        </Label>
      )}
      <Button onClick={create} className="min-h-12 bg-brand text-zinc-950 hover:bg-brand-hover">
        {t(pairing ? "photos.devices.newCode" : "photos.devices.create")}
      </Button>
    </section>
  );
}
