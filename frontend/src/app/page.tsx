import { getCurrentUser } from "@/lib/server-api";
import { redirect } from "next/navigation";
import { t } from "@/lib/lang";
import { postLoginTarget } from "@/lib/login-redirect";
import { LoginForm } from "@/components/login-form";
import { Logo } from "@/components/logo";

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ next?: string | string[] }> }) {
  const next = postLoginTarget((await searchParams).next);
  const user = await getCurrentUser();
  if (user) {
    redirect(next);
  }
  return (
    <main id="main-content" className="flex min-h-screen flex-col items-center justify-center px-4 relative overflow-hidden">
      <div className="fixed inset-0 bg-[radial-gradient(ellipse_at_center,color-mix(in_oklab,var(--sb-brand)_6%,transparent)_0%,transparent_70%)] pointer-events-none" />

      <div className="fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 size-[32rem] rounded-full border border-brand/5 pointer-events-none" />
      <div
        className="fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 size-[24rem] rounded-full border border-brand/10 pointer-events-none shadow-[0_0_4rem_color-mix(in_oklab,var(--sb-brand)_12%,transparent)]"
      />
      <div className="fixed top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 size-[16rem] rounded-full border border-brand/[0.15] pointer-events-none" />

      <header className="text-center mb-10">
        <Logo width={128} className="mx-auto mb-6 text-brand" />
        <h1 className="font-display text-[min(8vw,5rem)] whitespace-nowrap leading-none">
          {t("Welcome to")}{" "}
          <span className="text-brand">S</span>-Base
        </h1>
      </header>
      <LoginForm next={next} />
    </main>
  );
}
