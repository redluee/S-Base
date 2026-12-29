export interface Toast {
  id: number;
  message: string;
  undo?: () => void;
}

let current: Toast | null = null;
let counter = 0;
const listeners = new Set<() => void>();

const emit = () => {
  for (const listener of listeners) listener();
};

export function showToast(message: string, undo?: () => void): void {
  counter += 1;
  current = { id: counter, message, undo };
  emit();
}

export function dismissToast(id: number): void {
  if (current?.id !== id) return;
  current = null;
  emit();
}

export const toastStore = {
  subscribe(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
  get: () => current,
};
