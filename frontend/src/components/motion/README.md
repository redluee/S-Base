# components/motion

Shared interaction code (sheets, swipe, reorder, completion choreography, undo, copy, markdown). Pure helpers sit next to a hook or component that uses them and have `*.test.ts` files. Components carry no `todo.*` strings: pass labels as props. Ids are `string | number` unless noted.

| Export (file) | Signature | Use |
|---|---|---|
| `BottomSheet` (bottom-sheet.tsx) | `{ open, onClose, label, children, header?, sheetRef?, autoFocus?, className?, origin?: SheetOrigin \| null, centered? }` | Modal sheet with drag-to-close, keyboard inset, focus trap and morph from `origin`. |
| `originFrom` / `morphFrames` / `MORPH_MS` / `MORPH_EASING` (sheet-morph.ts) | `originFrom(el, color?) => SheetOrigin`; `morphFrames(origin, target: Box, radius) => Keyframe[]` | Capture a source element so a sheet or block morphs out of it. |
| `sheetDragOffset` / `shouldCloseSheet` / `keyboardInset` (sheet-drag.ts) | `shouldCloseSheet({ distance, velocity, height }) => boolean` | Pure drag-to-close and on-screen-keyboard maths for sheets. |
| `useBlockMorph` (use-block-morph.ts) | `({ origin: DOMRect \| null, beforeClose, onClosed }) => refs and handlers` | Open/close morph and drag-to-dismiss for a full block (detail view) refs: `card`, `backdrop`, `content`. |
| `shouldDismissDrag` / `createDebouncedSaver<T>` / `arrayMove<T>` / `moveForReorder<Id>` / `flipDeltas<Id>` / `sameOrder<Id>` / `reorderIndex` (block-motion.ts) | `createDebouncedSaver(save: (v: T) => void, delayMs) => { schedule, flush, cancel, pending }` | Small pure helpers: dismiss threshold, debounced autosave, array move, FLIP deltas, order equality. |
| `useListFlip<Id>` (use-list-flip.ts) | `(ids: Id[]) => { containerRef, trackRow(id, el), captureVisual() }` | FLIP slide animation when the order of rows changes. |
| `useReorder<Id>` (use-reorder.ts) | `(ids: Id[], onMove: (id: Id, move: Move<Id>) => void) => { dragging, rowProps(id, index) }` | Long-press (touch) or drag (mouse) reordering; spread `rowProps` on each row (`ref`, `style`, `dragging`, `onPointerDown`, `onClickCapture`). |
| `Move<Id>` and drag maths (reorder-helpers.ts) | `Move<Id> = { afterId: Id \| null; beforeId: Id \| null }`; `moveFromSlot(ids, from, to) => Move<Id> \| null`, `targetIndex`, `shiftFor`, `edgeScrollSpeed`, `blocksReorder` | Neutral move payload for the API plus slot, shift and edge-scroll maths. |
| `claimGesture` / `gestureOwner` / `releaseGesture` / `LONG_PRESS_MS` (gestures.ts) | `claimGesture(pointerId, "swipe" \| "reorder") => boolean` | Make swipe and reorder mutually exclusive per pointer. |
| `useRowSwipe` (use-row-swipe.ts) | `({ enabled, rowWidth, paint(offset, visual), onRelease(action: "delete" \| "complete" \| null, offset) }) => pointer handlers` | Horizontal swipe on a row with threshold, haptics and gesture claim. |
| `swipeThreshold` / `clampSwipe` / `swipeAction` / `swipeVisual` / `resolveSwipe` (swipe-progress.ts) | `swipeVisual(offset, threshold) => SwipeVisual` | Pure swipe progress maths behind `useRowSwipe`. |
| `paintSwipe` / `springBack` / `sweepWave` / `squash` / `collapse` / `swipeOut` / `playReturn` (row-animations.ts) | `paintSwipe(parts: RowParts, offset, visual, color)`; `collapse(parts, duration?)` | Imperative WAAPI row animations (swipe paint, squash, collapse, return). |
| `completionSteps` / `stepsEnd` / `returningDuration` / `deletionDuration` / `CompletionPhase` / `*_MS` / `EASE_OUT` / `SPRING_EASING` (choreography.ts) | `completionSteps() => PhaseStep[]` | Timing constants and the phase sequence of the complete/delete choreography. |
| `DustLayer` (dust.tsx) | `{ bursts: DustBurstData[]; onDone: (id: number) => void }` | Portal that plays dust bursts; push `{ id, color, particles }`. |
| `dustParticles` (dust-particles.ts) | `(rect: DustRect, durationMs, random?) => DustParticle[]` | Particle set for one burst from an element rect. |
| `RollingDigits` (rolling-digits.tsx) | `{ value: number }` | Odometer-style digits (render inside your own counter chip, `aria-hidden`). |
| `counterDigits` (counter-digits.ts) | `(value: number) => { key, digit }[]` | Stable keys per digit place for `RollingDigits`. |
| `useUndoStack<E>` (use-undo-stack.ts) | `(keyOf: (e: E) => string \| number) => { visible, seconds, push(e), pop() => E \| null }` | 5 s undo window, one entry per key, newest popped first. |
| `pushUndo` / `popUndo` / `expireUndo` / `secondsLeft` / `undoVisible` / `emptyUndo` (undo-stack.ts) | `pushUndo(state, entry, now, keyOf) => UndoState<E>` | Pure state behind `useUndoStack`. |
| `UndoButton` (undo-button.tsx) | `{ visible, seconds, onUndo, label: string, countdown: (seconds) => string }` | Presentational undo pill with countdown. |
| `useReducedMotion` / `prefersReducedMotion` (use-reduced-motion.ts) | `() => boolean` | Hook (SSR-safe) and one-shot read of the reduced-motion preference. |
| `haptic` (haptics.ts) | `(kind: "tick" \| "threshold" \| "pop" = "tick") => void` | Vibration feedback where supported. |
| `useCopy` (use-copy.ts) | `(onCopied?) => { state: "idle" \| "copied" \| "failed", copy(text) }` | Clipboard copy with 1.4 s feedback state. |
| `CopyButton` / `headerButton` (copy-button.tsx) | `{ state, label, description, disabled?, keepFocus?, onCopy }` | Copy button; "copied" and "failed" text come from `common.copy.*`. |
| `LightMarkdown` (light-markdown.tsx) | `{ source: string }` | Safe minimal markdown renderer (inline, lists, links). |
| `parseMarkdown` / `parseInline` / `safeHref` (markdown-parser.ts) | `parseMarkdown(source) => MarkdownBlock[]` | Parser behind `LightMarkdown`. |
| `Chip` / `ChipCount` / `chipClass` (chip.tsx) | `Chip({ active, ...buttonProps })`; `ChipCount({ value, active })` | Filter chip button (`aria-pressed`) and its count badge. |
| `CategoryIcon` / `CategoryTile` / `CATEGORY_ICONS` (category-icon.tsx) | `CategoryIcon({ icon: TodoIcon \| null, color?, className? })` | Icon from the shared `TODO_ICONS` set (also used by Lijstjes). |
| `PalettePicker` / `IconPicker` (palette-picker.tsx) | `PalettePicker({ value, onChange, label, colorLabel(color) })`; `IconPicker({ value, color, onChange, label, iconLabel(icon) })` | Colour and icon radio pickers; labels are props. |
| `usePress` (use-press.ts) | `(disabled = false) => PressProps` | Press feedback: scales the element while it is held, by pointer or keyboard. The element also needs the press class of its module (`fin-press`, `mov-press`). |
| `useBottomGap` / `bottomGap` (use-bottom-gap.ts) | `(current: string) => number` | Pixels to lift a navigation that is fixed to the bottom, for when a mobile browser hides part of the page below its toolbar. Measures again when `current` (the tab or path) changes. |
| `useFocusTrap` / `cycleFocus` (use-focus-trap.ts) | `(container: RefObject<HTMLElement \| null>) => void` | For an overlay that only exists while it is open: takes the focus, holds Tab inside, and gives it back afterwards. The container needs `tabIndex={-1}`. |
| `scrollerOf` (scroller.ts) | `(element: HTMLElement) => Scroller` | The element or window that scrolls a row, for edge scrolling while dragging. |
