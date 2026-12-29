"use client";

import { usePathname, useSearchParams } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { filterQuery, readFilters } from "./filter-query";
import { rememberQuery } from "./way-back";

const TYPING_MS = 300;

/**
 * Filters that live in the address, so the back button and a shared link bring the same list back.
 * The page answers at once; the address follows, for typed text once the typing stops.
 */
export function useUrlFilters<T extends Record<string, string>>(defaults: T) {
  const pathname = usePathname();
  const query = useSearchParams().toString();
  const [filters, setFilters] = useState(() => readFilters(query, defaults));
  const [seen, setSeen] = useState(query);
  const [written, setWritten] = useState(query);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  // A link to this same page, or the back button, changes the address without a new page.
  if (query !== seen) {
    setSeen(query);
    if (query !== written) {
      setWritten(query);
      setFilters(readFilters(query, defaults));
    }
  }

  useEffect(() => rememberQuery(pathname, query), [pathname, query]);

  useEffect(
    () => () => {
      if (timer.current) clearTimeout(timer.current);
    },
    [],
  );

  function set(change: Partial<T>, { typing = false } = {}) {
    const next = { ...filters, ...change };
    setFilters(next);
    if (timer.current) clearTimeout(timer.current);
    const write = () => {
      const target = filterQuery(next, defaults);
      setWritten(target);
      window.history.replaceState(null, "", `${window.location.pathname}${target ? `?${target}` : ""}`);
    };
    if (typing) timer.current = setTimeout(write, TYPING_MS);
    else write();
  }

  return { filters, set };
}
