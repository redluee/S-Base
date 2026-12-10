import { t } from "@/lib/lang";

/** Dutch name for an IMDb genre ("Comedy" → "Komedie"); unknown genres keep their IMDb name. */
export function genreLabel(genre: string): string {
  const key = `movies.genreName.${genre}`;
  const label = t(key);
  return label === key ? genre : label;
}
