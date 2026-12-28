"use client";

import Image from "next/image";
import { useState } from "react";
import type { PhotoDetail } from "@backend/types/photos";
import { photoFaceUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FaceNamer } from "../people/face-namer";

export function DetailsFaces({ detail, onChanged }: { detail: PhotoDetail; onChanged: () => void }) {
  const [openId, setOpenId] = useState<string | null>(null);
  const open = detail.faces.find((face) => face.id === openId);
  if (detail.faces.length === 0) return null;

  return (
    <section>
      <h3 className="mb-2 text-sm font-semibold text-white">{t("photos.peopleInPhoto")}</h3>
      <ul className="flex flex-wrap gap-2">
        {detail.faces.map((face) => (
          <li key={face.id}>
            <button
              type="button"
              aria-expanded={openId === face.id}
              onClick={() => setOpenId(openId === face.id ? null : face.id)}
              className={cn(
                "flex min-h-11 cursor-pointer items-center gap-2 rounded-full bg-secondary py-1 pr-3.5 pl-1 text-sm text-white",
                openId === face.id && "ring-2 ring-brand",
              )}
            >
              <Image src={photoFaceUrl(face.id)} alt="" width={36} height={36} unoptimized className="size-9 rounded-full object-cover" />
              {face.person?.name ?? t("photos.whoIsThis")}
              {face.person?.name && !face.confirmed && <span className="text-zinc-400">?</span>}
            </button>
          </li>
        ))}
      </ul>
      {open && (
        <div className="mt-3">
          <FaceNamer
            key={open.id}
            face={open}
            assetId={detail.id}
            onDone={() => {
              setOpenId(null);
              onChanged();
            }}
          />
        </div>
      )}
    </section>
  );
}
