import Image from "next/image";
import Link from "next/link";
import type { PhotoPerson } from "@backend/types/photos";
import { photoFaceUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";

export function FaceImage({ faceId, className }: { faceId: string | null; className: string }) {
  return (
    <span className={`relative block aspect-square overflow-hidden bg-secondary ${className}`}>
      {faceId && <Image src={photoFaceUrl(faceId)} alt="" fill unoptimized className="object-cover" />}
    </span>
  );
}

export function PersonCard({ person }: { person: PhotoPerson }) {
  return (
    <li>
      <Link href={`/photos/people/${person.id}`} className="group flex flex-col items-center gap-1.5 rounded-xl p-1 focus-visible:ring-3 focus-visible:ring-ring/50">
        <FaceImage faceId={person.faceId} className="w-full max-w-28 rounded-full ring-1 ring-foreground/10 group-hover:ring-foreground/40" />
        <span className="max-w-full truncate text-sm font-medium">{person.name ?? t("photos.people.who")}</span>
        <span className="text-xs text-muted-foreground">{t(person.count === 1 ? "photos.countOne" : "photos.countMany", { count: String(person.count) })}</span>
      </Link>
    </li>
  );
}
