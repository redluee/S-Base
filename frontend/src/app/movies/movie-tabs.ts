export const movieTabs = ["voor-jou", "watchlist", "gezien", "favorieten"] as const;
export type MovieTab = (typeof movieTabs)[number];

export function parseMovieTab(value: string | null): MovieTab {
  return (movieTabs as readonly string[]).includes(value ?? "") ? (value as MovieTab) : "voor-jou";
}

export function movieTabHref(tab: MovieTab): string {
  return tab === "voor-jou" ? "/movies" : `/movies?tab=${tab}`;
}

export function movieTabDirection(from: MovieTab, to: MovieTab): 1 | -1 {
  return movieTabs.indexOf(to) >= movieTabs.indexOf(from) ? 1 : -1;
}
