import { afterEach, beforeAll, beforeEach, describe, expect, it, spyOn } from "bun:test";
import { createLocalJWKSet, exportJWK, generateKeyPair, SignJWT, UnsecuredJWT, type JWTVerifyGetKey } from "jose";
import { CF_TOKEN_HEADER, verifiedCfEmail } from "./cf-access";
import { CF_EMAIL_HEADER } from "./backend";

const ISSUER = "https://team.cloudflareaccess.com";
const AUDIENCE = "app-audience-tag";
const SETTINGS = { NODE_ENV: "production", CF_ACCESS_TEAM_DOMAIN: "team.cloudflareaccess.com", CF_ACCESS_AUD: AUDIENCE };

type Key = Awaited<ReturnType<typeof generateKeyPair>>["privateKey"];

let cloudflare: Key;
let stranger: Key;
let keys: JWTVerifyGetKey;

beforeAll(async () => {
  const own = await generateKeyPair("RS256");
  cloudflare = own.privateKey;
  stranger = (await generateKeyPair("RS256")).privateKey;
  keys = createLocalJWKSet({ keys: [{ ...(await exportJWK(own.publicKey)), kid: "k1", alg: "RS256" }] });
});

const token = (
  claims: { email?: string; iss?: string; aud?: string; exp?: string } = {},
  key: Key = cloudflare,
) =>
  new SignJWT(claims.email === undefined ? {} : { email: claims.email })
    .setProtectedHeader({ alg: "RS256", kid: "k1" })
    .setIssuer(claims.iss ?? ISSUER)
    .setAudience(claims.aud ?? AUDIENCE)
    .setIssuedAt()
    .setExpirationTime(claims.exp ?? "5m")
    .sign(key);

const emailOf = (headers: Record<string, string>, env: Record<string, string | undefined> = SETTINGS) =>
  verifiedCfEmail(new Headers(headers), env, (issuer) => {
    expect(issuer).toBe(ISSUER);
    return keys;
  });

describe("verifiedCfEmail", () => {
  const logs: { mockRestore(): void }[] = [];
  beforeEach(() => {
    logs.push(spyOn(console, "error").mockImplementation(() => {}), spyOn(console, "warn").mockImplementation(() => {}));
  });
  afterEach(() => {
    for (const log of logs.splice(0)) log.mockRestore();
  });

  it("reads the address from a token that Cloudflare signed for this application", async () => {
    expect(await emailOf({ [CF_TOKEN_HEADER]: await token({ email: "someone@example.com" }) })).toBe("someone@example.com");
  });

  it("does not believe the plain header once verification is on", async () => {
    expect(await emailOf({ [CF_EMAIL_HEADER]: "admin@example.com" })).toBeNull();
    const headers = { [CF_EMAIL_HEADER]: "admin@example.com", [CF_TOKEN_HEADER]: await token({ email: "someone@example.com" }) };
    expect(await emailOf(headers)).toBe("someone@example.com");
  });

  it("refuses tokens that are forged, expired, or meant for something else", async () => {
    const email = "admin@example.com";
    const refused = [
      await token({ email }, stranger),
      await token({ email, exp: "-1m" }),
      await token({ email, aud: "another-application" }),
      await token({ email, iss: "https://other.cloudflareaccess.com" }),
      new UnsecuredJWT({ email }).setIssuer(ISSUER).setAudience(AUDIENCE).setExpirationTime("5m").encode(),
      await token({}),
      "not-a-token",
    ];
    for (const value of refused) expect(await emailOf({ [CF_TOKEN_HEADER]: value })).toBeNull();
  });

  it("accepts the team address in any notation", async () => {
    const env = { ...SETTINGS, CF_ACCESS_TEAM_DOMAIN: " https://team.cloudflareaccess.com/ " };
    expect(await emailOf({ [CF_TOKEN_HEADER]: await token({ email: "someone@example.com" }) }, env)).toBe("someone@example.com");
  });

  it("refuses everyone when only one of the two settings is there", async () => {
    const headers = { [CF_EMAIL_HEADER]: "a@example.com", [CF_TOKEN_HEADER]: await token({ email: "a@example.com" }) };
    expect(await emailOf(headers, { ...SETTINGS, CF_ACCESS_AUD: undefined })).toBeNull();
    expect(await emailOf(headers, { ...SETTINGS, CF_ACCESS_TEAM_DOMAIN: undefined })).toBeNull();
  });

  it("keeps using the plain header without settings", async () => {
    expect(await emailOf({ [CF_EMAIL_HEADER]: "a@example.com" }, { NODE_ENV: "production" })).toBe("a@example.com");
    expect(await emailOf({}, { NODE_ENV: "production" })).toBeNull();
  });
});
