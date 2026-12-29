"use client";

import { useState, useEffect } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage, McTemplate } from "@/lib/api";
import { t } from "@/lib/lang";
import { Loader2, Gamepad2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { LabelText } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import type { Engine } from "@backend/shared/minecraft";
import { ServerSettingsStep } from "../components/ServerSettingsStep";
import { settingsToProperties, useServerSettings } from "../components/useServerSettings";
import { ServerIdentityFields, VersionAndEngineFields } from "@/app/games/minecraft/components/server-fields";
import { WizardSteps } from "@/app/games/minecraft/components/wizard-steps";

export default function NewServerPage({ initialTemplates: templates }: { initialTemplates: McTemplate[] }) {
  const router = useRouter();
  const [step, setStep] = useState(1);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [versions, setVersions] = useState<string[]>([]);
  const [identity, setIdentity] = useState({ displayName: "", slug: "" });
  const { displayName, slug } = identity;
  const [mcVersion, setMcVersion] = useState("");
  const [engine, setEngine] = useState<Engine>("vanilla");
  const [templateId, setTemplateId] = useState<number | null>(null);
  const [javaArgs, setJavaArgs] = useState<string>("-Xms1G -Xmx2G");

  const settings = useServerSettings();

  useEffect(() => {
    api.minecraft.versions().then((vList) => {
      setVersions(vList);
      if (vList.length > 0) setMcVersion(vList[0]);
    }).catch((err) => setError(apiErrorMessage(err, "minecraft.loadFailed")));
  }, []);

  const handleTemplateSelect = (val: string) => {
    if (val === "none") {
      setTemplateId(null);
      settings.reset();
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
        settings.startFromTemplate(tmpl.name, tmpl.propertiesJson ? JSON.parse(tmpl.propertiesJson) : {});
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
            <ServerIdentityFields {...identity} onChange={setIdentity} />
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

            <VersionAndEngineFields versions={versions} mcVersion={mcVersion} onVersion={setMcVersion} engine={engine} onEngine={setEngine} />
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
