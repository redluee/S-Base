/** Reads the known filters from an address; anything else in it is left out. */
export function readFilters<T extends Record<string, string>>(query: string, defaults: T): T {
  const params = new URLSearchParams(query);
  return Object.fromEntries(Object.entries(defaults).map(([key, value]) => [key, params.get(key) ?? value])) as T;
}

/** The address for a set of filters: only what differs from the defaults. */
export function filterQuery<T extends Record<string, string>>(filters: T, defaults: T): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(filters)) if (value !== defaults[key]) params.set(key, value);
  return params.toString();
}
