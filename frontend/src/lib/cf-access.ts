import { createRemoteJWKSet, jwtVerify, type JWTVerifyGetKey } from "jose";
import { cfEmailOf } from "@/lib/backend";

export const CF_TOKEN_HEADER = "cf-access-jwt-assertion";

type Env = Record<string, string | undefined>;

const remoteKeys = new Map<string, JWTVerifyGetKey>();

function keysOf(issuer: string): JWTVerifyGetKey {
  const known = remoteKeys.get(issuer);
  if (known) return known;
  const keys = createRemoteJWKSet(new URL(`${issuer}/cdn-cgi/access/certs`));
  remoteKeys.set(issuer, keys);
  return keys;
}

const warned = new Set<string>();

function warnOnce(message: string) {
  if (warned.has(message)) return;
  warned.add(message);
  console.warn(message);
}

/**
 * The email address of the visitor according to Cloudflare Access. With CF_ACCESS_TEAM_DOMAIN and CF_ACCESS_AUD
 * it comes from the signed token. Without them the plain header is believed, which anyone who can reach this
 * server without the tunnel can write themselves. Null when Cloudflare did not vouch for anyone.
 */
export async function verifiedCfEmail(
  headers: Headers,
  env: Env = process.env,
  keysFor: (issuer: string) => JWTVerifyGetKey = keysOf,
): Promise<string | null> {
  const domain = env.CF_ACCESS_TEAM_DOMAIN?.trim();
  const audience = env.CF_ACCESS_AUD?.trim();
  if (!domain && !audience) {
    if (env.NODE_ENV === "production" && headers.has(CF_TOKEN_HEADER)) {
      warnOnce("The Cloudflare login is not verified. Set CF_ACCESS_TEAM_DOMAIN and CF_ACCESS_AUD.");
    }
    return cfEmailOf(headers) ?? null;
  }
  if (!domain || !audience) {
    console.error("Cloudflare login refused: set both CF_ACCESS_TEAM_DOMAIN and CF_ACCESS_AUD.");
    return null;
  }

  const token = headers.get(CF_TOKEN_HEADER);
  if (!token) return null;
  const issuer = `https://${domain.replace(/^https?:\/\//, "").replace(/\/+$/, "")}`;
  try {
    const { payload } = await jwtVerify(token, keysFor(issuer), { issuer, audience, algorithms: ["RS256"] });
    return typeof payload.email === "string" && payload.email ? payload.email : null;
  } catch (error) {
    console.error(`Cloudflare login refused: ${error instanceof Error ? error.message : String(error)}`);
    return null;
  }
}
