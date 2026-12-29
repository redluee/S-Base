export const FACE_AUTO = 0.4;
export const FACE_REVIEW = 0.32;
export const FACE_MARGIN = 0.08;
export const FACE_STRICT_AUTO = 0.5;
export const FACE_CONFIRM_CLUSTER = 0.5;
export const FACE_STRICT_REVIEW = 0.4;
export const FACE_CLUSTER = 0.55;
export const FACE_STRICT_CLUSTER = 0.65;
export const FACE_LOW_QUALITY = 0.5;
export const FACE_MIN_CLUSTER_QUALITY = 0.3;
export const FACE_TOP_K = 5;
export const FACE_SAME_BOX = 0.5;

export interface FaceThresholds {
  auto: number;
  review: number;
  cluster: number;
}

export function thresholdsFor(quality: number): FaceThresholds {
  return quality < FACE_LOW_QUALITY
    ? { auto: FACE_STRICT_AUTO, review: FACE_STRICT_REVIEW, cluster: FACE_STRICT_CLUSTER }
    : { auto: FACE_AUTO, review: FACE_REVIEW, cluster: FACE_CLUSTER };
}

export function dot(a: Float32Array, b: Float32Array): number {
  const length = Math.min(a.length, b.length);
  let sum = 0;
  for (let i = 0; i < length; i++) sum += a[i] * b[i];
  return sum;
}

export function topMean(similarities: number[], k = FACE_TOP_K): number {
  if (similarities.length === 0) return 0;
  const top = [...similarities].sort((a, b) => b - a).slice(0, k);
  return top.reduce((sum, value) => sum + value, 0) / top.length;
}

export interface PersonScore {
  personId: string;
  score: number;
}

export type FaceDecision =
  | { type: "auto"; personId: string; score: number }
  | { type: "review"; personId: string; score: number }
  | { type: "none" };

export function decideFace(scores: PersonScore[], quality: number): FaceDecision {
  const [best, second] = [...scores].sort((a, b) => b.score - a.score);
  const limits = thresholdsFor(quality);
  if (!best || best.score < limits.review) return { type: "none" };
  const clear = !second || best.score - second.score >= FACE_MARGIN;
  return { type: best.score >= limits.auto && clear ? "auto" : "review", ...best };
}

export function decideCluster(scores: PersonScore[], quality: number): string | null {
  const [best, second] = [...scores].sort((a, b) => b.score - a.score);
  if (!best || best.score < thresholdsFor(quality).cluster) return null;
  return !second || best.score - second.score >= FACE_MARGIN ? best.personId : null;
}

export interface Box {
  x: number;
  y: number;
  w: number;
  h: number;
}

export function overlap(a: Box, b: Box): number {
  const width = Math.min(a.x + a.w, b.x + b.w) - Math.max(a.x, b.x);
  const height = Math.min(a.y + a.h, b.y + b.h) - Math.max(a.y, b.y);
  if (width <= 0 || height <= 0) return 0;
  const shared = width * height;
  return shared / (a.w * a.h + b.w * b.h - shared);
}
