import type { Metadata } from "next";
import { t } from "@/lib/lang";
import { GuestClient } from "./client";

/** Nothing about the event may end up in a link preview or a search engine. */
export function generateMetadata(): Metadata {
  const title = t("photos.guest.metaTitle");
  return {
    title,
    description: t("photos.guest.metaDescription"),
    openGraph: { title, description: t("photos.guest.metaDescription") },
    robots: { index: false, follow: false },
    referrer: "no-referrer",
  };
}

export default async function GuestPage({ params }: { params: Promise<{ token: string }> }) {
  const { token } = await params;
  return <GuestClient key={token} token={token} />;
}
