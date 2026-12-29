import Image from "next/image";
import type { PhotoPersonRef } from "@backend/types/photos";
import { photoFaceUrl } from "@/lib/api/photos";
import { cn } from "@/lib/utils";

export function FaceAvatar({ person, className }: { person: PhotoPersonRef; className?: string }) {
  const classes = cn("size-8 shrink-0 rounded-full bg-zinc-800 object-cover", className);
  if (!person.faceId) {
    return <span aria-hidden="true" className={cn(classes, "grid place-items-center text-xs")}>{person.name?.[0] ?? "?"}</span>;
  }
  return <Image src={photoFaceUrl(person.faceId)} alt="" width={36} height={36} unoptimized className={classes} />;
}
