"use client";

import { cleanTypedSlug, type Engine, SLUG_MAX_LENGTH, SLUG_PATTERN, toServerSlug } from "@backend/shared/minecraft";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { LabelText } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

export interface ServerIdentity {
  displayName: string;
  slug: string;
}

/** Name and id of a server. The id follows the name until it is typed by hand; clearing it lets it follow again. */
export function ServerIdentityFields({ displayName, slug, onChange }: ServerIdentity & { onChange: (next: ServerIdentity) => void }) {
  const [ownSlug, setOwnSlug] = useState(slug !== "" && slug !== toServerSlug(displayName));
  return (
    <>
      <label className="block space-y-2">
        <LabelText>{t("Server name")}</LabelText>
        <Input
          value={displayName}
          onChange={(event) => onChange({ displayName: event.target.value, slug: ownSlug ? slug : toServerSlug(event.target.value) })}
          placeholder={t("Mijn Minecraft Server")}
          maxLength={64}
          required
        />
      </label>
      <label className="block space-y-2">
        <LabelText>{t("Server slug")}</LabelText>
        <Input
          value={slug}
          onChange={(event) => {
            setOwnSlug(event.target.value !== "");
            onChange({ displayName, slug: cleanTypedSlug(event.target.value) });
          }}
          placeholder={t("mijn-server")}
          pattern={SLUG_PATTERN}
          minLength={3}
          maxLength={SLUG_MAX_LENGTH}
          autoComplete="off"
          title={t("3-32 tekens (alleen kleine letters, cijfers en koppeltekens)")}
          required
        />
        <p className="text-xs text-zinc-500">{t("Slug must be 3-32 chars, lowercase, hyphens only.")}</p>
      </label>
    </>
  );
}

const ENGINE_STYLE: Record<Engine, { label: string; active: string }> = {
  vanilla: { label: "Vanilla", active: "bg-emerald-500 text-zinc-950 light:text-always-white hover:bg-emerald-400" },
  fabric: { label: "Fabric", active: "bg-amber-500 text-zinc-950 hover:bg-amber-400" },
};

export function VersionAndEngineFields({ versions, mcVersion, onVersion, engine, onEngine }: {
  versions: string[];
  mcVersion: string;
  onVersion: (version: string) => void;
  engine: Engine;
  onEngine: (engine: Engine) => void;
}) {
  return (
    <>
      <label className="block space-y-2">
        <LabelText>{t("Game version")}</LabelText>
        <Select value={mcVersion} onValueChange={(value) => onVersion(value ?? "")}>
          <SelectTrigger>
            <SelectValue placeholder={t("Game version")} />
          </SelectTrigger>
          <SelectContent>
            {versions.map((version) => (
              <SelectItem key={version} value={version}>{version}</SelectItem>
            ))}
          </SelectContent>
        </Select>
      </label>
      <div role="group" aria-labelledby="server-engine" className="space-y-2">
        <LabelText id="server-engine">{t("Engine")}</LabelText>
        <div className="flex gap-3">
          {(Object.keys(ENGINE_STYLE) as Engine[]).map((option) => (
            <Button
              key={option}
              type="button"
              variant={engine === option ? "default" : "outline"}
              aria-pressed={engine === option}
              onClick={() => onEngine(option)}
              className={cn("flex-1", engine === option && ENGINE_STYLE[option].active)}
            >
              {t(ENGINE_STYLE[option].label)}
            </Button>
          ))}
        </div>
      </div>
    </>
  );
}
