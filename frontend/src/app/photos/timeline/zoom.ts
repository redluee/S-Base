export const ZOOMS = ["years", "moments", "all"] as const;
export type TimelineZoom = (typeof ZOOMS)[number];

export interface TimelinePosition {
  zoom: TimelineZoom;
  month: string | null;
}

export function readPosition(params: { zoom?: string; month?: string }): TimelinePosition {
  const zoom = ZOOMS.find((value) => value === params.zoom) ?? "moments";
  const month = zoom === "all" && /^\d{4}-\d{2}$/.test(params.month ?? "") ? params.month! : null;
  return { zoom, month };
}

export function positionUrl({ zoom, month }: TimelinePosition): string {
  if (zoom === "moments") return "/photos";
  return `/photos?zoom=${zoom}${month ? `&month=${month}` : ""}`;
}
