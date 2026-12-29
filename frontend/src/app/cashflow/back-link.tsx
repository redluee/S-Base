"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import type { MouseEvent } from "react";
import { cn } from "@/lib/utils";
import { TEXT_BUTTON } from "./styles";
import { isPreviousPage, lastAddress } from "./way-back";

/**
 * Back to a list the way it was left: with its filters and, when it was the page before this one, at the same place.
 * `data-back` tells the leave guard, which stops the click before it gets here, that it is this link.
 */
export function BackLink({ href, label }: { href: string; label: string }) {
  const router = useRouter();
  function goBack(event: MouseEvent) {
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    const address = lastAddress(href);
    const isPrevious = isPreviousPage(href);
    if (!isPrevious && address === href) return;
    event.preventDefault();
    if (isPrevious) router.back();
    else router.push(address);
  }
  return (
    <Link href={href} data-back onClick={goBack} className={cn(TEXT_BUTTON, "-ml-2")}>
      <ArrowLeft className="size-4" aria-hidden="true" />
      {label}
    </Link>
  );
}
