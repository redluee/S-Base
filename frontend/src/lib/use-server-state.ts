"use client";

import { useState, type Dispatch, type SetStateAction } from "react";
import { isPageRefreshOutdated } from "./page-refresh";

/**
 * `useState` for data that comes from the server through props: when the page is refreshed, the new data
 * replaces the local copy, or is merged into it. Data that was read before the user's last change is skipped: the
 * page is then refreshed once more. For lists and details, not for form fields that hold unsaved input.
 */
export function useServerState<T>(
  data: T,
  merge?: (current: T, next: T) => T,
): [T, Dispatch<SetStateAction<T>>] {
  const [state, setState] = useState(data);
  const [source, setSource] = useState(data);
  if (!Object.is(source, data)) {
    setSource(data);
    if (!isPageRefreshOutdated()) setState(merge ? merge(state, data) : data);
  }
  return [state, setState];
}
