export function decodeVector(base64: string): Float32Array | null {
  const bytes = new Uint8Array(Buffer.from(base64, "base64"));
  if (bytes.byteLength === 0 || bytes.byteLength % 4 !== 0) return null;
  return normalize(new Float32Array(bytes.buffer));
}

export function normalize(vector: Float32Array): Float32Array | null {
  let sum = 0;
  for (const value of vector) sum += value * value;
  if (!(sum > 0) || !Number.isFinite(sum)) return null;
  const length = Math.sqrt(sum);
  for (let i = 0; i < vector.length; i++) vector[i] /= length;
  return vector;
}

export function vectorFromBlob(blob: Uint8Array): Float32Array {
  return new Float32Array(new Uint8Array(blob).buffer);
}

export class VectorSet {
  private ids: string[] = [];
  private slots = new Map<string, number>();
  private data = new Float32Array(0);
  private dimension = 0;

  get size(): number {
    return this.ids.length;
  }

  set(id: string, vector: Float32Array): void {
    this.dimension ||= vector.length;
    if (vector.length !== this.dimension) return;
    let slot = this.slots.get(id);
    if (slot === undefined) {
      slot = this.ids.length;
      this.ids.push(id);
      this.slots.set(id, slot);
      if ((slot + 1) * this.dimension > this.data.length) {
        const grown = new Float32Array(Math.max(64, (slot + 1) * 2) * this.dimension);
        grown.set(this.data);
        this.data = grown;
      }
    }
    this.data.set(vector, slot * this.dimension);
  }

  get(id: string): Float32Array | null {
    const slot = this.slots.get(id);
    return slot === undefined ? null : this.data.subarray(slot * this.dimension, (slot + 1) * this.dimension);
  }

  delete(id: string): void {
    const slot = this.slots.get(id);
    if (slot === undefined) return;
    const last = this.ids.length - 1;
    if (slot !== last) {
      const moved = this.ids[last];
      this.data.copyWithin(slot * this.dimension, last * this.dimension, (last + 1) * this.dimension);
      this.ids[slot] = moved;
      this.slots.set(moved, slot);
    }
    this.ids.pop();
    this.slots.delete(id);
  }

  scan(query: Float32Array, floor: number, visit: (id: string, score: number) => void): void {
    if (query.length !== this.dimension) return;
    const { data, dimension } = this;
    for (let slot = 0; slot < this.ids.length; slot++) {
      const offset = slot * dimension;
      let sum = 0;
      for (let i = 0; i < dimension; i++) sum += data[offset + i] * query[i];
      if (sum >= floor) visit(this.ids[slot], sum);
    }
  }
}
