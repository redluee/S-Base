"use client";

import { useSyncExternalStore } from "react";

const ROUTE_EVENT = "lists:route";
const BASE = "/lists";

export function listIdFromSearch(search: string): string | null {
  const id = new URLSearchParams(search).get("list");
  return id && /^[0-9a-f-]{8,64}$/i.test(id) ? id : null;
}

export function listHref(id: string | null): string {
  return id ? `${BASE}?list=${encodeURIComponent(id)}` : BASE;
}

function subscribe(listener: () => void): () => void {
  window.addEventListener("popstate", listener);
  window.addEventListener(ROUTE_EVENT, listener);
  return () => {
    window.removeEventListener("popstate", listener);
    window.removeEventListener(ROUTE_EVENT, listener);
  };
}

let pushed = 0;

export function pushList(id: string): void {
  window.history.pushState(null, "", listHref(id));
  pushed += 1;
  window.dispatchEvent(new Event(ROUTE_EVENT));
}

export function leaveList(): void {
  if (pushed > 0) {
    pushed -= 1;
    window.history.back();
    return;
  }
  window.history.replaceState(null, "", listHref(null));
  window.dispatchEvent(new Event(ROUTE_EVENT));
}

export function useListRoute(): string | null {
  const search = useSyncExternalStore(subscribe, () => window.location.search, () => "");
  return listIdFromSearch(search);
}
