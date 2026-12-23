import { cn } from "@/lib/utils";

interface PhotoProps {
  url: string | null;
  label?: string;
  className?: string;
}

export function Photo({ url, label = "", className }: PhotoProps) {
  const cssUrl = url ? `url("${url.replace(/["\\()]/g, encodeURIComponent)}")` : undefined;
  return (
    <span
      role={label ? "img" : undefined}
      aria-label={label || undefined}
      aria-hidden={label ? undefined : true}
      className={cn("block bg-foreground/[0.06] bg-cover bg-center", className)}
      style={cssUrl ? { backgroundImage: cssUrl } : undefined}
    />
  );
}
