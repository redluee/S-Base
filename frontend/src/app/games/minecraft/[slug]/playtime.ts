export function formatPlaytime(seconds?: number | null): string {
  const minutes = Math.floor((seconds ?? 0) / 60);
  if (minutes < 1) return "< 1 min";
  const hours = Math.floor(minutes / 60);
  return hours > 0 ? `${hours}u ${minutes % 60}m` : `${minutes} min`;
}
