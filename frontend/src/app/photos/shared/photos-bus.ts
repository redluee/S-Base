type Listener = () => void;

const listeners = new Set<Listener>();

export function onPhotosChanged(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function notifyPhotosChanged(): void {
  for (const listener of listeners) listener();
}
