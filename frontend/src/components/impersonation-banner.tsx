"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage } from "@/lib/api";
import { setPageUser } from "@/lib/api/page-user";
import { t } from "@/lib/lang";
import { UserCheck, ArrowRightLeft, Loader2 } from "lucide-react";

interface ImpersonationBannerProps {
  username: string;
  impersonatedBy: string;
}

export function useStopImpersonation() {
  const router = useRouter();
  const [isStopping, setIsStopping] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function stop() {
    setIsStopping(true);
    setError(null);
    try {
      const { user } = await api.stopImpersonate();
      setPageUser(user.id);
      router.push("/pulse");
      router.refresh();
    } catch (err) {
      setError(apiErrorMessage(err, "auth.adminUnavailable"));
      setIsStopping(false);
    }
  }

  return { stop, isStopping, error };
}

export function ImpersonationBanner({ username, impersonatedBy }: ImpersonationBannerProps) {
  const { stop: handleStopImpersonation, isStopping, error } = useStopImpersonation();

  return (
    <div className="bg-amber-500/15 light:bg-amber-950 border-b border-amber-500/30 text-amber-200 px-4 py-2 text-xs backdrop-blur-md sticky top-0 z-50 transition-all animate-in fade-in slide-in-from-top-1">
      <div className="max-w-7xl mx-auto flex flex-col sm:flex-row items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-center sm:text-left">
          <div className="size-5 rounded-md bg-amber-500/20 border border-amber-500/40 flex items-center justify-center text-amber-400 shrink-0">
            <UserCheck className="size-3.5" />
          </div>
          <span className="font-medium text-amber-100 light:text-amber-200">
            {t("Test mode active")}:{" "}
            <span className="text-zinc-300">
              {t("You are currently logged in as {username} (impersonated by {admin})", {
                username,
                admin: impersonatedBy,
              })}
            </span>
          </span>
          {error && <span role="alert" className="text-red-300">{error}</span>}
        </div>

        <button
          onClick={handleStopImpersonation}
          disabled={isStopping}
          className="max-sm:min-h-11 inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-amber-500 hover:bg-amber-400 text-zinc-950 font-bold text-xs shadow-sm transition-colors cursor-pointer disabled:opacity-50 shrink-0"
        >
          {isStopping ? (
            <>
              <Loader2 className="size-3 animate-spin" />
              <span>{t("Returning to admin...")}</span>
            </>
          ) : (
            <>
              <ArrowRightLeft className="size-3" />
              <span>{t("Stop impersonation")}</span>
            </>
          )}
        </button>
      </div>
    </div>
  );
}
