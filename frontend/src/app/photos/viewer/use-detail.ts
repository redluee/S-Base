"use client";

import { useCallback, useEffect, useState } from "react";
import type { PhotoDetail } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";

export function useDetail(id: string) {
  const [detail, setDetail] = useState<PhotoDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

  const reload = useCallback(async () => {
    try {
      setDetail(await photosApi.asset(id));
      setError(null);
    } catch (reason) {
      setError(apiErrorMessage(reason, "photos.loadFailed"));
    }
  }, [id]);

  useEffect(() => {
    let alive = true;
    photosApi.asset(id).then(
      (value) => alive && setDetail(value),
      (reason) => alive && setError(apiErrorMessage(reason, "photos.loadFailed")),
    );
    return () => {
      alive = false;
    };
  }, [id]);

  return { detail: detail?.id === id ? detail : null, setDetail, error, reload };
}
