import {
  useLayoutEffect,
  useRef,
  useState,
  type Dispatch,
  type DragEvent,
  type KeyboardEvent,
  type SetStateAction,
} from "react";
import { dropIndex, moveRow, rowShifts } from "./row-order";

const TRANSPARENT_PIXEL = "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7";

interface Drag {
  from: number;
  to: number;
  middles: number[];
  heights: number[];
  gap: number;
}

/**
 * Reordering for the rows of a form: drag by the handle, arrow keys on the handle, or `move`
 * from buttons. The rows must be the only children of the container while there are any.
 */
export function useRowReorder<T extends { id: string }>(rows: T[], setRows: Dispatch<SetStateAction<T[]>>) {
  const container = useRef<HTMLDivElement>(null);
  const drag = useRef<Drag | null>(null);
  const topsBefore = useRef(new Map<string, number>());
  const [dragIndex, setDragIndex] = useState<number | null>(null);

  const elements = () => [...(container.current?.children ?? [])] as HTMLElement[];

  useLayoutEffect(() => {
    const before = topsBefore.current;
    if (before.size === 0) return;
    elements().forEach((el, i) => {
      const previous = before.get(rows[i]?.id);
      const shift = previous === undefined ? 0 : previous - el.getBoundingClientRect().top;
      if (shift === 0) return;
      el.style.transition = "none";
      el.style.transform = `translateY(${shift}px)`;
      requestAnimationFrame(() => {
        el.style.transition = "transform 300ms cubic-bezier(0.23, 1, 0.32, 1)";
        el.style.transform = "";
      });
    });
    before.clear();
  }, [rows]);

  const move = (from: number, to: number) => {
    if (to < 0 || to >= rows.length) return;
    elements().forEach((el, i) => {
      if (rows[i]) topsBefore.current.set(rows[i].id, el.getBoundingClientRect().top);
    });
    setRows((current) => moveRow(current, from, to));
  };

  const shiftRows = (shifts: number[] | null, transition: string) => {
    elements().forEach((el, i) => {
      el.style.transition = transition;
      el.style.transform = shifts?.[i] ? `translateY(${shifts[i]}px)` : "";
    });
  };

  const onDragStart = (event: DragEvent, from: number) => {
    const box = container.current;
    if (!box) return;
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", String(from));
    const image = new Image();
    image.src = TRANSPARENT_PIXEL;
    event.dataTransfer.setDragImage(image, 0, 0);
    const top = box.getBoundingClientRect().top;
    const rects = elements().map((el) => el.getBoundingClientRect());
    drag.current = {
      from,
      to: from,
      middles: rects.map((rect) => rect.top - top + rect.height / 2),
      heights: rects.map((rect) => rect.height),
      gap: parseFloat(getComputedStyle(box).rowGap) || 0,
    };
    setDragIndex(from);
  };

  const onDragEnd = () => {
    if (drag.current) shiftRows(null, "transform 150ms ease-out");
    drag.current = null;
    setDragIndex(null);
  };

  const dropZone = {
    // Rows slide under a pointer that stands still; without this the browser refuses the drop there.
    onDragEnter: (event: DragEvent) => {
      if (drag.current) event.preventDefault();
    },
    onDragOver: (event: DragEvent) => {
      const current = drag.current;
      if (!current || !container.current) return;
      event.preventDefault();
      event.dataTransfer.dropEffect = "move";
      const to = dropIndex(current.middles, current.from, event.clientY - container.current.getBoundingClientRect().top);
      if (to === current.to) return;
      current.to = to;
      shiftRows(rowShifts(current.heights, current.gap, current.from, to), "transform 150ms ease-out");
    },
    onDrop: (event: DragEvent) => {
      const current = drag.current;
      if (!current) return;
      event.preventDefault();
      drag.current = null;
      shiftRows(null, "none");
      setDragIndex(null);
      setRows((list) => moveRow(list, current.from, current.to));
    },
  };

  const handle = (index: number) => ({
    role: "button",
    tabIndex: 0,
    draggable: true,
    onDragStart: (event: DragEvent) => onDragStart(event, index),
    onDragEnd,
    onKeyDown: (event: KeyboardEvent) => {
      if (event.key !== "ArrowUp" && event.key !== "ArrowDown") return;
      event.preventDefault();
      move(index, event.key === "ArrowUp" ? index - 1 : index + 1);
    },
  });

  return { container, dragIndex, move, handle, dropZone };
}
