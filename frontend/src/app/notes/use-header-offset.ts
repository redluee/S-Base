"use client";

import { useEffect, useState } from "react";

export function useHeaderOffset(): number {
  const [offset, setOffset] = useState(0);
  useEffect(() => {
    const header = document.querySelector("body header");
    if (!(header instanceof HTMLElement) || getComputedStyle(header).position !== "sticky") return;
    const measure = () => setOffset(header.getBoundingClientRect().height);
    measure();
    const observer = new ResizeObserver(measure);
    observer.observe(header);
    return () => observer.disconnect();
  }, []);
  return offset;
}
