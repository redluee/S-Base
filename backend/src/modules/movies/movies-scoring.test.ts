import { describe, expect, it } from "bun:test";
import { MATCH_PERCENT_MAX, MATCH_PERCENT_MIN } from "../../shared/movies";
import {
  bayesianRating,
  billingWeight,
  type Credits,
  calibrateMatchK,
  coldStartPercent,
  coldStartScore,
  diversify,
  GENRE_DAMPING_MIN,
  genreFit,
  inverseDocumentFrequency,
  MATCH_TOP_MAX,
  MATCH_TOP_MIN,
  MATCH_TOP_TARGET,
  matchPercent,
  mildIdf,
  peopleNorm,
  peopleScore,
  qualityScore,
  recommendationScore,
  relativeAffinities,
  type ScoreParts,
  type ScoringEntry,
  sameFranchise,
  signalWeight,
  similarityScore,
} from "./movies-scoring";

const entry = (values: Partial<ScoringEntry>): ScoringEntry => ({
  rating: null,
  watchCount: 0,
  onWatchlist: false,
  dismissed: false,
  favourite: false,
  ...values,
});

const parts = (values: Partial<ScoreParts>): ScoreParts => ({
  people: 0,
  genreFit: 0,
  genreDamping: 1,
  decadeFit: 0,
  quality: 0,
  ...values,
});

describe("signalWeight", () => {
  it("centres ratings on the middle of the scale and clamps them", () => {
    expect(signalWeight(entry({ rating: 5, watchCount: 1 }))).toBe(1);
    expect(signalWeight(entry({ rating: 4, watchCount: 1 }))).toBe(0.5);
    expect(signalWeight(entry({ rating: 3, watchCount: 1 }))).toBe(0);
    expect(signalWeight(entry({ rating: 2, watchCount: 1 }))).toBe(-0.5);
    expect(signalWeight(entry({ rating: 1, watchCount: 1 }))).toBe(-1);
  });

  it("keeps a user who only rates 4 and 5 positive", () => {
    for (const rating of [4, 5, 4, 5, 5]) expect(signalWeight(entry({ rating, watchCount: 1 }))).toBeGreaterThan(0);
  });

  it("gives unrated watches, rewatches, dismissals and watchlist picks their fixed weights", () => {
    expect(signalWeight(entry({ watchCount: 1 }))).toBeCloseTo(0.3);
    expect(signalWeight(entry({ watchCount: 2 }))).toBeCloseTo(0.45);
    expect(signalWeight(entry({ watchCount: 4 }))).toBeCloseTo(0.75);
    expect(signalWeight(entry({ watchCount: 9 }))).toBeCloseTo(0.75);
    expect(signalWeight(entry({ rating: 4, watchCount: 3 }))).toBeCloseTo(0.8);
    expect(signalWeight(entry({ dismissed: true }))).toBeCloseTo(-0.3);
    expect(signalWeight(entry({ onWatchlist: true }))).toBeCloseTo(0.15);
    expect(signalWeight(entry({}))).toBe(0);
  });

  it("makes a favourite the strongest positive signal", () => {
    expect(signalWeight(entry({ watchCount: 1, favourite: true }))).toBeCloseTo(1.25);
    expect(signalWeight(entry({ rating: 2, watchCount: 1, favourite: true }))).toBeCloseTo(1.25);
    expect(signalWeight(entry({ rating: 5, watchCount: 3, favourite: true }))).toBeCloseTo(1.55);
    expect(signalWeight(entry({ rating: 5, watchCount: 1, favourite: true }))).toBeGreaterThan(
      signalWeight(entry({ rating: 5, watchCount: 1 })),
    );
  });
});

describe("billingWeight", () => {
  it("decays with the billing order", () => {
    expect(billingWeight(1)).toBe(1);
    expect(billingWeight(2)).toBeCloseTo(0.8);
    expect(billingWeight(5)).toBeCloseTo(0.5);
    expect(billingWeight(0)).toBe(1);
  });
});

describe("inverse document frequency", () => {
  it("rewards rare features and never goes negative", () => {
    expect(inverseDocumentFrequency(0, 1000)).toBeCloseTo(Math.log(1000));
    expect(inverseDocumentFrequency(9, 1000)).toBeGreaterThan(inverseDocumentFrequency(99, 1000));
    expect(inverseDocumentFrequency(1000, 1000)).toBe(0);
    expect(inverseDocumentFrequency(5, 0)).toBe(0);
  });

  it("stays mild for people, between a half and one", () => {
    expect(mildIdf(0, 20_000)).toBeCloseTo(1);
    expect(mildIdf(20_000, 20_000)).toBeCloseTo(0.5);
    expect(mildIdf(5, 20_000)).toBeGreaterThan(mildIdf(50, 20_000));
    expect(mildIdf(50, 20_000) / mildIdf(5, 20_000)).toBeGreaterThan(0.85);
    expect(mildIdf(3, 1)).toBe(1);
  });
});

describe("quality", () => {
  it("pulls thinly voted ratings towards the catalogue mean", () => {
    expect(bayesianRating(9, 25_000, 7)).toBeCloseTo(8);
    expect(bayesianRating(9, 0, 7)).toBe(7);
    expect(bayesianRating(9.5, 7_000, 6.5)).toBeLessThan(bayesianRating(8.5, 1_000_000, 6.5));
    expect(bayesianRating(8, 10, 6, 0)).toBe(8);
  });

  it("normalises the Bayesian rating above the catalogue mean to 0..1", () => {
    expect(qualityScore(6, 6.5)).toBe(0);
    expect(qualityScore(10, 6.5)).toBe(1);
    expect(qualityScore(8.25, 6.5)).toBeCloseTo(0.5);
  });

  it("lets a 9.3 beat a 4.9 with the same similarity", () => {
    const mean = 6.5;
    const great = qualityScore(bayesianRating(9.3, 3_000_000, mean), mean);
    const poor = qualityScore(bayesianRating(4.9, 60_000, mean), mean);
    const fit = { people: 0.4, genreFit: 0.6 };
    expect(recommendationScore(parts({ ...fit, quality: great }))).toBeGreaterThan(
      recommendationScore(parts({ ...fit, quality: poor })) + 0.4,
    );
  });
});

describe("peopleScore", () => {
  const profile = new Map([
    ["director:nm1", 1],
    ["writer:nm2", 1],
    ["actor:nm3", 1],
    ["actor:nm4", -1],
  ]);

  it("weighs directors above actors above writers and stays bounded", () => {
    const director = peopleScore(profile, [{ key: "director:nm1", type: "director", billing: 1 }]);
    const actor = peopleScore(profile, [{ key: "actor:nm3", type: "actor", billing: 1 }]);
    const writer = peopleScore(profile, [{ key: "writer:nm2", type: "writer", billing: 1 }]);
    expect(director).toBeGreaterThan(actor);
    expect(actor).toBeGreaterThan(writer);
    const huge = new Map([["director:nm1", 1000]]);
    expect(peopleScore(huge, [{ key: "director:nm1", type: "director", billing: 1 }])).toBeLessThanOrEqual(1);
  });

  it("ignores genres, decades and unknown people and lets disliked people push down", () => {
    expect(
      peopleScore(new Map([["genre:Drama", 5]]), [
        { key: "genre:Drama", type: "genre", billing: 1 },
        { key: "actor:nm9", type: "actor", billing: 1 },
      ]),
    ).toBe(0);
    expect(peopleScore(profile, [{ key: "actor:nm4", type: "actor", billing: 1 }])).toBeLessThan(0);
  });

  it("normalises people for large libraries only", () => {
    expect(peopleNorm(4)).toBe(1);
    expect(peopleNorm(10)).toBe(1);
    expect(peopleNorm(250)).toBeCloseTo(5);
  });
});

describe("genre affinity", () => {
  const affinity = relativeAffinities(
    new Map([
      ["Horror", 4],
      ["Drama", 2],
      ["Comedy", -2],
    ]),
  );

  it("scales affinities to the strongest genre", () => {
    expect(affinity.get("Horror")).toBe(1);
    expect(affinity.get("Drama")).toBe(0.5);
    expect(affinity.get("Comedy")).toBe(-0.5);
    expect(relativeAffinities(new Map([["Drama", -1]])).size).toBe(0);
  });

  it("damps candidates outside the liked genres", () => {
    const horror = genreFit(affinity, ["Horror", "Mystery"]);
    const scifi = genreFit(affinity, ["Sci-Fi", "Adventure"]);
    expect(horror.damping).toBe(1);
    expect(scifi.damping).toBe(GENRE_DAMPING_MIN);
    expect(horror.fit).toBeCloseTo(0.75);
    expect(scifi.fit).toBe(0);
    expect(genreFit(affinity, ["Comedy"]).fit).toBeLessThan(0);
    expect(genreFit(new Map(), ["Drama"])).toEqual({ fit: 0, damping: 1 });
  });

  it("does not promote a rare genre the user has no signal for", () => {
    expect(genreFit(affinity, ["News"]).fit).toBe(0);
  });

  it("damps the people and quality terms of an out-of-genre film", () => {
    const inGenre = parts({ people: 0.8, genreFit: 0.75, quality: 0.5 });
    const outOfGenre = parts({ people: 0.8, genreFit: 0, genreDamping: GENRE_DAMPING_MIN, quality: 0.5 });
    expect(recommendationScore(inGenre)).toBeGreaterThan(recommendationScore(outOfGenre) * 1.8);
    expect(similarityScore(parts({ genreFit: -0.5 }))).toBeLessThan(0);
  });
});

describe("matchPercent", () => {
  it("is bounded", () => {
    expect(matchPercent(-5, 1)).toBe(MATCH_PERCENT_MIN);
    expect(matchPercent(0, 1)).toBe(MATCH_PERCENT_MIN);
    expect(matchPercent(Number.NaN, 1)).toBe(MATCH_PERCENT_MIN);
    expect(matchPercent(1, 0)).toBe(MATCH_PERCENT_MIN);
    expect(matchPercent(1e9, 1)).toBe(MATCH_PERCENT_MAX);
    expect(matchPercent(Number.POSITIVE_INFINITY, 1)).toBe(MATCH_PERCENT_MAX);
  });

  it("is monotonic and deterministic", () => {
    let previous = 0;
    for (let score = 0; score <= 10; score += 0.05) {
      const percent = matchPercent(score, 1.3);
      expect(percent).toBeGreaterThanOrEqual(previous);
      expect(Number.isInteger(percent)).toBe(true);
      previous = percent;
    }
    expect(matchPercent(1.3, 1.3)).toBe(63);
  });

  it("spreads a realistic top 30 without a cliff", () => {
    const scores = Array.from({ length: 30 }, (_, index) => 1.6 - index * 0.02);
    const k = calibrateMatchK(scores[0]);
    const percents = scores.map((score) => matchPercent(score, k));
    expect(percents[0]).toBeGreaterThanOrEqual(85);
    expect(percents[0]).toBeLessThanOrEqual(97);
    expect(percents.filter((percent) => percent === percents[0]).length).toBeLessThan(4);
    for (let index = 1; index < percents.length; index++) {
      expect(percents[index - 1] - percents[index]).toBeLessThanOrEqual(3);
    }
    expect(percents[0] - percents[29]).toBeGreaterThanOrEqual(8);
  });
});

describe("calibrateMatchK", () => {
  const reference = 0.5;
  const anchor = -Math.log(1 - (MATCH_TOP_TARGET - 1) / (MATCH_PERCENT_MAX - 1));
  const topScore = reference * anchor;
  const topPercent = (score: number) => matchPercent(score, calibrateMatchK(score, reference));

  it("maps the reference top score to the target", () => {
    expect(topPercent(topScore)).toBe(MATCH_TOP_TARGET);
  });

  it("keeps stronger tops higher and weaker tops lower, inside the top band", () => {
    expect(topPercent(topScore * 1.5)).toBeGreaterThan(MATCH_TOP_TARGET);
    expect(topPercent(topScore / 1.5)).toBeLessThan(MATCH_TOP_TARGET);
    for (const factor of [0.001, 0.1, 0.5, 1, 2, 10, 1000]) {
      expect(topPercent(topScore * factor)).toBeGreaterThanOrEqual(MATCH_TOP_MIN);
      expect(topPercent(topScore * factor)).toBeLessThanOrEqual(MATCH_TOP_MAX);
    }
    expect(calibrateMatchK(0, reference)).toBe(reference);
  });
});

describe("cold start", () => {
  it("ranks by matching genres first, then quality", () => {
    expect(coldStartScore(2, 0)).toBeGreaterThan(coldStartScore(1, 1));
    expect(coldStartScore(1, 0.8)).toBeGreaterThan(coldStartScore(1, 0.2));
  });

  it("spreads percents down the list", () => {
    expect(coldStartPercent(0, 31)).toBe(92);
    expect(coldStartPercent(30, 31)).toBe(70);
    expect(coldStartPercent(15, 31)).toBe(81);
    expect(coldStartPercent(0, 1)).toBe(92);
  });
});

describe("diversify", () => {
  const credits = (directors: string[], writers: string[] = []): Credits => ({ directors, writers });
  const ids = (items: { id: number }[]) => items.map((item) => item.id);

  it("recognises a franchise by two shared writers or a shared director and writer", () => {
    expect(sameFranchise(credits(["a"], ["w1", "w2"]), credits(["b"], ["w1", "w2", "w3"]))).toBe(true);
    expect(sameFranchise(credits(["a"], ["w1"]), credits(["a"], ["w1"]))).toBe(true);
    expect(sameFranchise(credits(["a"], ["w1"]), credits(["b"], ["w1"]))).toBe(false);
    expect(sameFranchise(credits(["a"], ["w1"]), credits(["a"], ["w2"]))).toBe(false);
  });

  it("allows two films per director and drops the rest without reordering", () => {
    const items = [
      { id: 1, ...credits(["a"]) },
      { id: 2, ...credits(["a"]) },
      { id: 3, ...credits(["a"]) },
      { id: 4, ...credits(["b"]) },
      { id: 5, ...credits(["a", "c"]) },
      { id: 6, ...credits([]) },
      { id: 7, ...credits(["c"]) },
    ];
    expect(ids(diversify(items, (item) => item, 10))).toEqual([1, 2, 4, 6, 7]);
    expect(ids(diversify(items, (item) => item, 3))).toEqual([1, 2, 4]);
  });

  it("allows two films per franchise, also when they are chained", () => {
    const items = [
      { id: 1, ...credits(["a"], ["w1", "w2"]) },
      { id: 2, ...credits(["b"], ["w1", "w2"]) },
      { id: 3, ...credits(["c"], ["w1", "w2"]) },
      { id: 4, ...credits(["d"], ["x"]) },
      { id: 5, ...credits(["b"], ["w1"]) },
      { id: 6, ...credits(["e"], ["w2", "w3"]) },
    ];
    expect(ids(diversify(items, (item) => item, 10))).toEqual([1, 2, 4, 6]);
  });

  it("only caps inside the window", () => {
    const items = [1, 2, 3, 4].map((id) => ({ id, ...credits(["a"]) }));
    expect(ids(diversify(items, (item) => item, 10, 2))).toEqual([1, 2, 3, 4]);
    expect(diversify([], (item: { id: number } & Credits) => item, 5)).toEqual([]);
  });
});
