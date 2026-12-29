import { describe, expect, it } from "bun:test";
import { AppError } from "../../utils/errors";
import { fetchFromAddress, guardedGet, type PreviewDeps } from "./link-fetch";

type Responder = (url: string, init: RequestInit) => Response | Promise<Response>;

function deps(respond: Responder, addresses: Record<string, string[]> = {}) {
  const fetched: string[] = [];
  const looked: string[] = [];
  const value: PreviewDeps = {
    fetch: async (url, init) => {
      fetched.push(url);
      return respond(url, init);
    },
    lookup: async (host) => {
      looked.push(host);
      return addresses[host] ?? ["93.184.216.34"];
    },
  };
  return { value, fetched, looked };
}

const html = (body = "<title>x</title>") =>
  new Response(body, { headers: { "content-type": "text/html; charset=utf-8" } });
const redirect = (location: string) => new Response(null, { status: 302, headers: { location } });

async function failure(promise: Promise<unknown>): Promise<AppError> {
  try {
    await promise;
  } catch (error) {
    if (error instanceof AppError) return error;
  }
  throw new Error("expected a failure");
}

async function expectBlocked(promise: Promise<unknown>) {
  const error = await failure(promise);
  expect(error.status).toBe(502);
  expect(error.key).toBe("lists.previewFailed");
}

describe("fetchFromAddress", () => {
  it("connects to the address that was checked, under the name of the site", async () => {
    using server = Bun.serve({
      port: 0,
      hostname: "127.0.0.1",
      fetch: (request) => new Response(request.headers.get("host")),
    });
    const url = `http://shop.invalid:${server.port}/page`;
    const response = await fetchFromAddress(url, {}, ["::ffff:0:1", "127.0.0.1"]);
    expect(await response.text()).toBe(`shop.invalid:${server.port}`);
    await expect(fetchFromAddress(url, {}, [])).rejects.toBeInstanceOf(AppError);
  });
});

describe("guardedGet", () => {
  it("hands the checked addresses to the request, so a second lookup cannot change them", async () => {
    const used: string[][] = [];
    const d = deps(() => html(), { "shop.example.com": ["93.184.216.34"] });
    const fetchPage = d.value.fetch;
    d.value.fetch = (url, init, addresses) => {
      used.push(addresses);
      return fetchPage(url, init, addresses);
    };
    await guardedGet("https://shop.example.com/a", "html", d.value);
    expect(used).toEqual([["93.184.216.34"]]);
    expect(d.looked).toEqual(["shop.example.com"]);
  });

  it("fetches a public page without cookies and with a generic agent", async () => {
    let seen: RequestInit = {};
    const d = deps((_, init) => {
      seen = init;
      return html("<title>Hello</title>");
    });
    const page = await guardedGet("https://shop.example.com/a", "html", d.value);
    expect(new TextDecoder().decode(page.body)).toBe("<title>Hello</title>");
    expect(page.contentType).toBe("text/html");
    expect(seen.credentials).toBe("omit");
    expect(seen.redirect).toBe("manual");
    const headers = seen.headers as Record<string, string>;
    expect(headers["User-Agent"]).toContain("LinkPreview");
    expect(Object.keys(headers).some((key) => /cookie|authorization/i.test(key))).toBe(false);
  });

  it("refuses other schemes, odd ports and credentials before any request", async () => {
    const d = deps(() => html());
    for (const url of [
      "ftp://example.com/",
      "file:///etc/passwd",
      "https://example.com:8443/",
      "http://example.com:22/",
      "https://user:pass@example.com/",
      "not a url",
    ]) {
      await expectBlocked(guardedGet(url, "html", d.value));
    }
    expect(d.fetched).toEqual([]);
  });

  it("accepts the default ports", async () => {
    const d = deps(() => html());
    await guardedGet("http://example.com:80/", "html", d.value);
    await guardedGet("https://example.com:443/", "html", d.value);
    expect(d.fetched.length).toBe(2);
  });

  it("refuses hosts that resolve to a blocked range, including a mixed answer", async () => {
    const hosts: Record<string, string[]> = {
      loopback: ["127.0.0.1"],
      private10: ["10.0.0.5"],
      private172: ["172.20.0.1"],
      private192: ["192.168.0.10"],
      linklocal: ["169.254.169.254"],
      cgnat: ["100.100.0.1"],
      multicast: ["224.0.0.251"],
      unspecified: ["0.0.0.0"],
      ula: ["fd00::1"],
      mapped: ["::ffff:127.0.0.1"],
      mixed: ["93.184.216.34", "10.0.0.1"],
      empty: [],
    };
    const d = deps(() => html(), hosts);
    for (const host of Object.keys(hosts)) await expectBlocked(guardedGet(`https://${host}/`, "html", d.value));
    expect(d.fetched).toEqual([]);
  });

  it("refuses literal blocked addresses without a lookup", async () => {
    const d = deps(() => html());
    for (const url of ["http://127.0.0.1/", "http://[::1]/", "http://169.254.169.254/latest", "http://[fd00::1]/"]) {
      await expectBlocked(guardedGet(url, "html", d.value));
    }
    expect(d.looked).toEqual([]);
    expect(d.fetched).toEqual([]);
  });

  it("follows redirects by hand and checks every hop", async () => {
    const d = deps((url) =>
      url === "https://a.example.com/" ? redirect("https://b.example.com/page") : html("<title>b</title>"),
    );
    const page = await guardedGet("https://a.example.com/", "html", d.value);
    expect(page.url).toBe("https://b.example.com/page");
    expect(d.looked).toEqual(["a.example.com", "b.example.com"]);
  });

  it("refuses a redirect to a private address", async () => {
    const d = deps((url) => (url === "https://a.example.com/" ? redirect("http://10.0.0.1/admin") : html()));
    await expectBlocked(guardedGet("https://a.example.com/", "html", d.value));
    expect(d.fetched).toEqual(["https://a.example.com/"]);
  });

  it("refuses a redirect to a hostname that resolves privately and to a bad scheme or port", async () => {
    for (const target of ["https://internal.example.com/", "ftp://example.com/", "https://example.com:8080/"]) {
      const d = deps((url) => (url === "https://a.example.com/" ? redirect(target) : html()), {
        "internal.example.com": ["192.168.1.5"],
      });
      await expectBlocked(guardedGet("https://a.example.com/", "html", d.value));
      expect(d.fetched).toEqual(["https://a.example.com/"]);
    }
  });

  it("stops after five redirects and on a redirect without location", async () => {
    let hops = 0;
    const loop = deps(() => redirect(`https://example.com/${++hops}`));
    await expectBlocked(guardedGet("https://example.com/", "html", loop.value));
    expect(loop.fetched.length).toBe(6);
    await expectBlocked(
      guardedGet("https://example.com/", "html", deps(() => new Response(null, { status: 302 })).value),
    );
  });

  it("refuses a body over the limit, declared or streamed", async () => {
    const declared = deps(
      () => new Response("x", { headers: { "content-type": "text/html", "content-length": String(4 * 1024 * 1024) } }),
    );
    await expectBlocked(guardedGet("https://example.com/", "html", declared.value));
    const streamed = deps(
      () => new Response(new Uint8Array(3 * 1024 * 1024 + 1), { headers: { "content-type": "text/html" } }),
    );
    await expectBlocked(guardedGet("https://example.com/", "html", streamed.value));
    const image = deps(
      () => new Response(new Uint8Array(8 * 1024 * 1024 + 1), { headers: { "content-type": "image/png" } }),
    );
    await expectBlocked(guardedGet("https://example.com/a.png", "image", image.value));
  });

  it("accepts a body at the limit", async () => {
    const d = deps(() => new Response(new Uint8Array(3 * 1024 * 1024), { headers: { "content-type": "text/html" } }));
    const page = await guardedGet("https://example.com/", "html", d.value);
    expect(page.body.byteLength).toBe(3 * 1024 * 1024);
  });

  it("refuses the wrong content type", async () => {
    const json = deps(() => new Response("{}", { headers: { "content-type": "application/json" } }));
    await expectBlocked(guardedGet("https://example.com/", "html", json.value));
    const none = deps(() => new Response("x"));
    await expectBlocked(guardedGet("https://example.com/", "html", none.value));
    const asImage = deps(() => html());
    await expectBlocked(guardedGet("https://example.com/a.png", "image", asImage.value));
  });

  it("allows image types but never SVG", async () => {
    const png = deps(() => new Response(new Uint8Array([1, 2]), { headers: { "content-type": "image/png" } }));
    expect((await guardedGet("https://example.com/a.png", "image", png.value)).contentType).toBe("image/png");
    const svg = deps(() => new Response("<svg/>", { headers: { "content-type": "image/svg+xml" } }));
    await expectBlocked(guardedGet("https://example.com/a.svg", "image", svg.value));
  });

  it("fails on HTTP errors, network errors and lookup errors", async () => {
    await expectBlocked(
      guardedGet("https://example.com/", "html", deps(() => new Response("no", { status: 500 })).value),
    );
    await expectBlocked(
      guardedGet(
        "https://example.com/",
        "html",
        deps(() => {
          throw new Error("offline");
        }).value,
      ),
    );
    const failingLookup: PreviewDeps = {
      fetch: async () => html(),
      lookup: async () => {
        throw new Error("no dns");
      },
    };
    await expectBlocked(guardedGet("https://example.com/", "html", failingLookup));
  });

  it("gives up after the timeout", async () => {
    const slow = deps(
      (_, init) =>
        new Promise<Response>((_, reject) =>
          init.signal?.addEventListener("abort", () => reject(new Error("aborted"))),
        ),
    );
    await expectBlocked(guardedGet("https://example.com/", "html", slow.value, 30));
  });
});
