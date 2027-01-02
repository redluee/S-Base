import Image from "next/image";
import type { ReactNode } from "react";
import type { PhotoAsset } from "@backend/types/photos";
import { photoFileUrl } from "@/lib/api/photos";
import { cn } from "@/lib/utils";

/** A picture filling its positioned parent, on its own tint while loading or unprocessed. */
export function CoverImage({ asset, large = false }: { asset: PhotoAsset | null | undefined; large?: boolean }) {
  if (!asset) return <span className="absolute inset-0 bg-zinc-900" />;
  return (
    <span className="absolute inset-0 bg-zinc-900" style={{ backgroundColor: asset.tint ?? undefined }}>
      {asset.status === "ready" && (
        <Image src={photoFileUrl(asset.id, large ? "screen" : "thumb")} alt="" fill unoptimized className="object-cover" />
      )}
    </span>
  );
}

export function CoverCard({
  asset,
  label,
  large,
  className,
  onClick,
  children,
}: {
  asset: PhotoAsset | null | undefined;
  label: string;
  large?: boolean;
  className?: string;
  onClick: () => void;
  children?: ReactNode;
}) {
  return (
    <button
      type="button"
      aria-label={label}
      data-theme={children ? "dark" : undefined}
      onClick={onClick}
      className={cn(
        "relative block cursor-pointer overflow-hidden bg-zinc-900 text-left text-white focus-visible:outline-2 focus-visible:outline-brand",
        className,
      )}
    >
      <CoverImage asset={asset} large={large} />
      {children && (
        <>
          <span className="absolute inset-x-0 top-2/5 bottom-0 bg-gradient-to-t from-black/85 to-transparent" />
          {children}
        </>
      )}
    </button>
  );
}
