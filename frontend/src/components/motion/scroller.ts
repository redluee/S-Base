export interface Scroller {
  top: () => number;
  by: (dy: number) => void;
  view: () => { top: number; height: number };
}

const pageScroller: Scroller = {
  top: () => window.scrollY,
  by: (dy) => window.scrollBy(0, dy),
  view: () => ({ top: 0, height: window.innerHeight }),
};

// The part of the page that scrolls an element: the closest scrolling container, or the page.
export function scrollerOf(element: HTMLElement): Scroller {
  for (let node = element.parentElement; node && node !== document.body; node = node.parentElement) {
    const { overflowY } = window.getComputedStyle(node);
    if (overflowY !== "auto" && overflowY !== "scroll") continue;
    if (node.scrollHeight <= node.clientHeight) continue;
    const container = node;
    return {
      top: () => container.scrollTop,
      by: (dy) => container.scrollBy(0, dy),
      view: () => {
        const box = container.getBoundingClientRect();
        const top = Math.max(0, box.top);
        return { top, height: Math.min(window.innerHeight, box.bottom) - top };
      },
    };
  }
  return pageScroller;
}
