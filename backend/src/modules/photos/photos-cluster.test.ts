import { describe, expect, it } from "bun:test";
import { type ClusterPoint, clusterPhotos, findHome, isCasual } from "./photos-cluster";

const HOME = { lat: 52.09, lon: 5.12 };
const ROME = { lat: 41.9, lon: 12.5 };
const VENICE = { lat: 45.44, lon: 12.33 };
const NEARBY = { lat: 52.37, lon: 4.9 };

let sequence = 0;

function series(
  start: string,
  count: number,
  minutes: number,
  at: { lat: number; lon: number } | null,
  casual = false,
): ClusterPoint[] {
  const from = Date.parse(`${start}Z`);
  return Array.from({ length: count }, (_, index) => ({
    id: `p${String(sequence++).padStart(5, "0")}`,
    takenAt: new Date(from + index * minutes * 60_000).toISOString().slice(0, 19),
    lat: at?.lat ?? null,
    lon: at?.lon ?? null,
    casual,
  }));
}

const daily = () =>
  Array.from({ length: 20 }, (_, day) =>
    series(`2024-01-${String(day + 1).padStart(2, "0")}T09:00:00`, 1, 1, HOME),
  ).flat();

describe("home detection", () => {
  it("prefers the area with the most distinct days over the busiest holiday", () => {
    const home = findHome([...daily(), ...series("2024-07-01T10:00:00", 500, 5, ROME)]);
    expect(home?.lat).toBeCloseTo(HOME.lat, 1);
    expect(home?.lon).toBeCloseTo(HOME.lon, 1);
  });

  it("only looks at the last two years", () => {
    const old = Array.from({ length: 60 }, (_, day) =>
      series(new Date(Date.UTC(2015, 0, day + 1, 9)).toISOString().slice(0, 19), 1, 1, ROME),
    ).flat();
    expect(findHome([...old, ...daily()])?.lat).toBeCloseTo(HOME.lat, 1);
  });

  it("is unknown without locations", () => {
    expect(findHome(series("2024-01-01T10:00:00", 5, 1, null))).toBeNull();
  });
});

describe("trips", () => {
  it("joins cities over nights into one trip", () => {
    const trip = [
      ...series("2024-07-01T10:00:00", 4, 60, ROME),
      ...series("2024-07-02T18:00:00", 4, 60, VENICE),
      ...series("2024-07-04T12:00:00", 2, 60, VENICE),
    ];
    const clusters = clusterPhotos([...daily(), ...trip]);
    expect(clusters).toHaveLength(1);
    expect(clusters[0]).toMatchObject({ kind: "trip", startAt: "2024-07-01T10:00:00" });
    expect(clusters[0].ids).toEqual(trip.map((point) => point.id));
  });

  it("keeps a trip together over quiet days away from home", () => {
    const first = series("2024-07-01T10:00:00", 5, 30, ROME);
    const second = series("2024-07-05T10:00:00", 4, 30, ROME);
    const clusters = clusterPhotos([...daily(), ...first, ...second]);
    expect(clusters.map((cluster) => cluster.ids.length)).toEqual([9]);
  });

  it("splits on a gap over five days and needs five photos", () => {
    const first = series("2024-07-01T10:00:00", 5, 30, ROME);
    const second = series("2024-07-08T10:00:00", 4, 30, ROME);
    const clusters = clusterPhotos([...daily(), ...first, ...second]);
    expect(clusters.map((cluster) => cluster.ids.length)).toEqual([5]);
  });

  it("ends when a photo at home sits in between", () => {
    const points = [
      ...series("2024-07-01T08:00:00", 5, 30, ROME),
      ...series("2024-07-01T20:00:00", 1, 1, HOME),
      ...series("2024-07-02T08:00:00", 5, 30, ROME),
    ];
    expect(clusterPhotos([...daily(), ...points]).map((cluster) => cluster.ids.length)).toEqual([5, 5]);
  });

  it("includes photos without coordinates, both nearby in time and between", () => {
    const points = [
      ...series("2024-07-01T10:00:00", 5, 30, ROME),
      ...series("2024-07-01T13:00:00", 3, 10, null),
      ...series("2024-07-02T03:00:00", 1, 1, null),
      ...series("2024-07-02T16:00:00", 2, 10, ROME),
    ];
    const [trip] = clusterPhotos([...daily(), ...points]);
    expect(trip.ids).toHaveLength(11);
  });

  it("lets photos without coordinates inherit from neighbours to reach the minimum", () => {
    const points = [...series("2024-07-01T10:00:00", 1, 1, ROME), ...series("2024-07-01T11:00:00", 4, 30, null)];
    expect(clusterPhotos([...daily(), ...points])[0]).toMatchObject({ kind: "trip" });
    const late = [...series("2024-08-01T10:00:00", 1, 1, ROME), ...series("2024-08-02T11:00:00", 4, 30, null)];
    expect(clusterPhotos([...daily(), ...late])).toHaveLength(0);
  });
});

describe("occasions", () => {
  it("needs twelve photos near home within ten hours", () => {
    expect(clusterPhotos([...daily(), ...series("2024-03-01T18:00:00", 11, 10, NEARBY)])).toHaveLength(0);
    const party = clusterPhotos([...daily(), ...series("2024-03-01T18:00:00", 12, 30, NEARBY)]);
    expect(party).toMatchObject([{ kind: "occasion", startAt: "2024-03-01T18:00:00" }]);
  });

  it("splits on gaps over three hours and ignores thin long runs", () => {
    const split = [...series("2024-03-01T08:00:00", 6, 10, HOME), ...series("2024-03-01T14:00:00", 6, 10, HOME)];
    expect(clusterPhotos([...daily(), ...split])).toHaveLength(0);
    expect(clusterPhotos([...daily(), ...series("2024-03-05T00:00:00", 14, 110, HOME)])).toHaveLength(0);
  });

  it("works without any location", () => {
    expect(clusterPhotos(series("2024-03-01T18:00:00", 12, 5, null))).toHaveLength(1);
  });

  it("uses wall clock time across midnight", () => {
    const [night] = clusterPhotos(series("2024-12-31T23:00:00", 14, 10, null));
    expect(night).toMatchObject({ startAt: "2024-12-31T23:00:00", endAt: "2025-01-01T01:10:00" });
  });
});

describe("casual images", () => {
  it("never create events but join one that exists", () => {
    expect(clusterPhotos(series("2024-03-01T18:00:00", 40, 2, null, true))).toHaveLength(0);
    const forwarded = series("2024-03-01T18:30:00", 3, 5, null, true);
    const [party] = clusterPhotos([...series("2024-03-01T18:00:00", 12, 10, null), ...forwarded]);
    expect(party.ids).toHaveLength(15);
  });

  it("recognises messaging images and screenshots without camera data", () => {
    const image = (name: string, camera: string | null = null, folder: string | null = null) =>
      isCasual({ name, camera, folder });
    expect(image("IMG-20240101-WA0003.jpg")).toBe(true);
    expect(image("Screenshot_20240101.png")).toBe(true);
    expect(image("a.jpg", null, "DCIM/Screenshots")).toBe(true);
    expect(image("IMG-20240101-WA0003.jpg", "Pixel 8")).toBe(false);
    expect(image("IMG_1234.jpg")).toBe(false);
  });
});

describe("scale", () => {
  it("clusters 100k photos quickly", () => {
    const points = Array.from({ length: 2000 }, (_, day) =>
      series(new Date(Date.UTC(2019, 0, day + 1, 9)).toISOString().slice(0, 19), 50, 5, day % 90 === 0 ? ROME : HOME),
    ).flat();
    const started = performance.now();
    expect(clusterPhotos(points).length).toBeGreaterThan(1000);
    expect(performance.now() - started).toBeLessThan(5000);
  });
});
