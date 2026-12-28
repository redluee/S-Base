import type { PhotosIndex } from "./photos-index";
import {
  decideCluster,
  decideFace,
  dot,
  FACE_MIN_CLUSTER_QUALITY,
  FACE_REVIEW,
  type PersonScore,
  thresholdsFor,
  topMean,
} from "./photos-match";
import {
  assignFace,
  createPerson,
  dropEmptyPeople,
  type FaceRecord,
  faceRecords,
  memberFaces,
  openFaces,
  peopleInAsset,
  referenceFaces,
  rejectedPeople,
} from "./photos-face-records";

export class PhotosMatcher {
  constructor(private readonly index: PhotosIndex) {}

  place(face: FaceRecord): void {
    if (face.assignment === "confirmed") return;
    const vectors = this.index.faces(face.userId);
    const vector = vectors.get(face.id)?.slice();
    if (!vector) return;
    const similarities = new Map<string, number>();
    vectors.scan(vector, FACE_REVIEW, (id, score) => {
      if (id !== face.id) similarities.set(id, score);
    });
    const hits = faceRecords(face.userId, [...similarities.keys()]);
    const excluded = new Set([...rejectedPeople(face.id), ...peopleInAsset(face.assetId, face.id)]);
    const allowed = hits.filter((hit) => !hit.personId || !excluded.has(hit.personId));

    const named = this.scores(face.userId, vector, allowed, true);
    const decision = decideFace(named, face.quality);
    if (decision.type === "auto") {
      assignFace(face.id, decision.personId, "auto");
      this.index.unsuggest(face.id);
      return;
    }
    if (decision.type === "review") {
      assignFace(face.id, null, "none");
      this.index.suggest(face.userId, { faceId: face.id, personId: decision.personId, score: decision.score });
      return;
    }
    this.index.unsuggest(face.id);
    if (face.personId && !face.personName) return;
    this.cluster(face, vector, allowed, similarities);
  }

  rematch(userId: number, personIds: string[]): void {
    const vectors = this.index.faces(userId);
    const references = personIds
      .flatMap((personId) => referenceFaces(personId))
      .flatMap((id) => vectors.get(id)?.slice() ?? []);
    if (references.length === 0) return;
    const emptied = new Set<string>();
    for (const face of openFaces(userId)) {
      const vector = vectors.get(face.id);
      if (!vector || !references.some((reference) => dot(reference, vector) >= FACE_REVIEW)) continue;
      const current = faceRecords(userId, [face.id])[0];
      if (!current || current.personName) continue;
      if (current.personId) emptied.add(current.personId);
      this.place(current);
    }
    for (const id of dropEmptyPeople(userId, emptied)) this.index.unsuggestPerson(id);
  }

  private scores(userId: number, vector: Float32Array, hits: FaceRecord[], named: boolean): PersonScore[] {
    const vectors = this.index.faces(userId);
    const people = new Set(hits.flatMap((hit) => (hit.personId && !!hit.personName === named ? [hit.personId] : [])));
    return [...people].flatMap((personId) => {
      const ids = named ? referenceFaces(personId) : memberFaces(personId);
      const similarities = ids.flatMap((id) => {
        const other = vectors.get(id);
        return other ? [dot(vector, other)] : [];
      });
      return similarities.length ? [{ personId, score: topMean(similarities) }] : [];
    });
  }

  private cluster(face: FaceRecord, vector: Float32Array, hits: FaceRecord[], similarities: Map<string, number>) {
    if (face.quality < FACE_MIN_CLUSTER_QUALITY) {
      assignFace(face.id, null, "none");
      return;
    }
    const personId = decideCluster(this.scores(face.userId, vector, hits, false), face.quality);
    if (personId) {
      assignFace(face.id, personId, "auto");
      return;
    }
    const limit = thresholdsFor(face.quality).cluster;
    const partner = hits
      .filter(
        (hit) =>
          !hit.personId &&
          hit.assetId !== face.assetId &&
          hit.quality >= FACE_MIN_CLUSTER_QUALITY &&
          (similarities.get(hit.id) ?? 0) >= Math.max(limit, thresholdsFor(hit.quality).cluster),
      )
      .sort((a, b) => (similarities.get(b.id) ?? 0) - (similarities.get(a.id) ?? 0))[0];
    if (!partner) {
      assignFace(face.id, null, "none");
      return;
    }
    const created = createPerson(face.userId, null);
    assignFace(face.id, created, "auto");
    assignFace(partner.id, created, "auto");
    this.index.unsuggest(partner.id);
  }
}
