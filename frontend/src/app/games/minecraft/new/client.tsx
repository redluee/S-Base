"use client";

import { useState, useEffect } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage, McTemplate } from "@/lib/api";
import { t } from "@/lib/lang";
import { Loader2, Gamepad2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label, LabelText } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { defaultMotd, SLUG_MAX_LENGTH, SLUG_PATTERN, toServerSlug, type Engine } from "@backend/shared/minecraft";
import { ServerSettingsStep } from "../components/ServerSettingsStep";
import { settingsToProperties, useServerSettings } from "../components/useServerSettings";
import { WizardSteps } from "@/app/games/minecraft/components/wizard-steps";

export default function NewServerPage({ initialTemplates: templates }: { initialTemplates: McTemplate[] }) {
  const router = useRouter();
  const [step, setStep] = useState(1);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [versions, setVersions] = useState<string[]>([]);
  const [displayName, setDisplayName] = useState("");
  const [slug, setSlug] = useState("");
  const [mcVersion, setMcVersion] = useState("");
  const [engine, setEngine] = useState<Engine>("vanilla");
  const [templateId, setTemplateId] = useState<number | null>(null);
  const [javaArgs, setJavaArgs] = useState<string>("-Xms1G -Xmx2G");

  const settings = useServerSettings();
  const { motd, setMotd } = settings;

  useEffect(() => {
    api.minecraft.versions().then((vList) => {
      setVersions(vList);
      if (vList.length > 0) setMcVersion(vList[0]);
    }).catch((err) => setError(apiErrorMessage(err, "minecraft.loadFailed")));
  }, []);

  const handleNameChange = (val: string) => {
    setDisplayName(val);
    if (step === 1) {
      setSlug(toServerSlug(val));
      if (!motd) {
        setMotd(defaultMotd(val));
      }
    }
  };

  const handleTemplateSelect = (val: string) => {
    if (val === "none") {
      setTemplateId(null);
    } else {
      const id = parseInt(val, 10);
      setTemplateId(id);
      const tmpl = templates.find((t) => t.templateId === id);
      if (tmpl) {
        setMcVersion(tmpl.mcVersion);
        setEngine(tmpl.engine as Engine);
        if (tmpl.javaArgs) {
          setJavaArgs(tmpl.javaArgs);
        }
        if (tmpl.propertiesJson) {
          settings.applyProperties(JSON.parse(tmpl.propertiesJson));
        }
      }
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (step < 3) {
      setStep(step + 1);
      return;
    }

    setLoading(true);
    setError("");
    try {
      await api.minecraft.servers.create({
        slug,
        displayName,
        engine,
        mcVersion,
        javaArgs: javaArgs.trim() || undefined,
        templateId: templateId || undefined,
      });

      const propsToUpdate = settingsToProperties(settings, displayName, { includeSeed: true });
      await api.minecraft.servers.properties.update(slug, propsToUpdate);

      router.push(`/games/minecraft/${slug}`);
    } catch (err: unknown) {
      setError(apiErrorMessage(err, "minecraft.createFailed"));
      setLoading(false);
    }
  };

  return (
    <div className="p-4 sm:p-6 max-w-3xl mx-auto space-y-8">
      <div className="flex items-center gap-3">
        <div className="size-10 rounded-xl bg-brand/15 border border-brand/30 flex items-center justify-center text-brand">
          <Gamepad2 className="size-5" />
        </div>
        <div>
          <h1 className="font-display text-2xl text-zinc-100 font-black">{t("Create Server")}</h1>
        </div>
      </div>

      <WizardSteps current={step} steps={[t("Basic Info"), t("Engine & Version"), t("Properties")]} />

      <form onSubmit={handleSubmit} className="p-6 rounded-2xl bg-zinc-900 border border-white/10 space-y-6">
        {error && (
          <div role="alert" className="p-3 bg-red-500/10 border border-red-500/20 text-red-400 rounded-lg text-sm">
            {error}
          </div>
        )}
        {step === 1 && (
          <div className="space-y-4 animate-in fade-in">
            <label className="block space-y-2">
              <LabelText>{t("Server name")}</LabelText>
              <Input
                value={displayName}
                onChange={(e) => handleNameChange(e.target.value)}
                placeholder={t("Mijn Minecraft Server")}
                maxLength={64}
                required
              />
            </label>
            <label className="block space-y-2">
              <LabelText>{t("Server slug")}</LabelText>
              <Input
                value={slug}
                onChange={(e) => setSlug(e.target.value.toLowerCase().replace(/[^a-z0-9-]/g, "").slice(0, SLUG_MAX_LENGTH))}
                placeholder={t("mijn-server")}
                pattern={SLUG_PATTERN}
                minLength={3}
                maxLength={32}
                autoComplete="off"
                title={t("3-32 tekens (alleen kleine letters, cijfers en koppeltekens)")}
                required
              />
              <p className="text-xs text-zinc-500">{t("Slug must be 3-32 chars, lowercase, hyphens only.")}</p>
            </label>
          </div>
        )}
        {step === 2 && (
          <div className="space-y-4 animate-in fade-in">
            <label className="block space-y-2">
              <LabelText>{t("Inherits from template")}</LabelText>
              <Select value={templateId ? templateId.toString() : "none"} onValueChange={(v) => handleTemplateSelect(v ?? "none")}>
                <SelectTrigger>
                  <SelectValue placeholder={t("Templates")} />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="none">{t("None")}</SelectItem>
                  {templates.map((tmpl) => (
                    <SelectItem key={tmpl.templateId} value={tmpl.templateId.toString()}>
                      {tmpl.name} (v{tmpl.mcVersion})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </label>

            <label className="block space-y-2">
              <LabelText>{t("Game version")}</LabelText>
              <Select value={mcVersion} onValueChange={(v) => setMcVersion(v ?? "")}>
                <SelectTrigger>
                  <SelectValue placeholder={t("Game version")} />
                </SelectTrigger>
                <SelectContent>
                  {versions.map((v) => (
                    <SelectItem key={v} value={v}>{v}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </label>

            <div className="space-y-2">
              <Label>{t("Engine")}</Label>
              <div className="flex gap-4">
                <Button
                  type="button"
                  variant={engine === "vanilla" ? "default" : "outline"}
                  onClick={() => setEngine("vanilla")}
                  className={engine === "vanilla" ? "bg-emerald-500 hover:bg-emerald-400 text-zinc-950" : ""}
                >
                  {t("Vanilla")}
                </Button>
                <Button
                  type="button"
                  variant={engine === "fabric" ? "default" : "outline"}
                  onClick={() => setEngine("fabric")}
                  className={engine === "fabric" ? "bg-amber-500 hover:bg-amber-600 text-white" : ""}
                >
                  {t("Fabric")}
                </Button>
              </div>
            </div>
          </div>
        )}

        {step === 3 && <ServerSettingsStep settings={settings} serverName={displayName} javaArgs={javaArgs} setJavaArgs={setJavaArgs} engine={engine} idPrefix="server" showSeed />}

        <div className="flex justify-between pt-4 border-t border-white/5">
          {step > 1 ? (
            <Button type="button" variant="outline" onClick={() => setStep(step - 1)}>
              {t("Previous")}
            </Button>
          ) : (
            <div />
          )}

          <Button type="submit" disabled={loading || (step === 1 && (!displayName || !slug))}>
            {loading ? (
              <>
                <Loader2 className="size-4 animate-spin mr-2" />
                {t("Creating server...")}
              </>
            ) : step < 3 ? (
              t("Next")
            ) : (
              t("Create Server")
            )}
          </Button>
        </div>
      </form>
    </div>
  );
}
