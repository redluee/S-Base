"use client";

import { useEffect, useState } from "react";
import { cn } from "@/lib/utils";
import type { CoverSettings } from "./cover-settings";

/** The cover photo, faded in only once it can be painted in one go. */
export function CoverPhoto({ cover }: { cover: CoverSettings }) {
  const [ready, setReady] = useState(false);

  useEffect(() => {
    let current = true;
    const image = new Image();
    image.src = cover.image;
    const show = () => {
      if (current) setReady(true);
    };
    void image.decode().then(show, show);
    return () => {
      current = false;
    };
  }, [cover.image]);

  return (
    <div
      className={cn("absolute inset-0 bg-cover bg-[center_38%] transition-opacity duration-700 ease-out", ready ? "opacity-100" : "opacity-0")}
      style={{
        backgroundImage: ready ? `url(${JSON.stringify(cover.image)})` : undefined,
        filter: `blur(${cover.blur}px) brightness(${cover.brightness}%)`,
        transform: cover.blur > 0 ? "scale(1.12)" : undefined,
      }}
    />
  );
}
