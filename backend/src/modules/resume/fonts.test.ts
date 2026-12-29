import { afterAll, afterEach, describe, expect, it, spyOn } from "bun:test";
import { ensureGoogleFont, isValidFontValue, resolveFontFile } from "./fonts";

const face = (weight: number, file: string) =>
  `@font-face { font-weight: ${weight}; src: url(https://fonts.gstatic.com/s/${file}) format('truetype'); }`;

describe("google fonts", () => {
  const fetchMock = spyOn(globalThis, "fetch");
  const answer = (reply: (url: string) => Response | Promise<Response>) =>
    fetchMock.mockImplementation(Object.assign(async (url: unknown) => reply(String(url)), { preconnect: () => {} }));

  afterEach(() => {
    fetchMock.mockReset();
  });

  afterAll(() => fetchMock.mockRestore());

  it("stores a font once and uses the regular face when there is no bold", async () => {
    answer((url) => new Response(url.includes("googleapis") ? face(400, "one.ttf") : "font-bytes"));
    const font = await ensureGoogleFont("Example One");
    expect(font).toEqual({
      family: "Example One",
      regularUrl: "/api/resume/fonts/file/example-one-400.ttf",
      boldUrl: "/api/resume/fonts/file/example-one-700.ttf",
    });
    expect(await Bun.file(resolveFontFile("example-one-700.ttf") ?? "").text()).toBe("font-bytes");
    fetchMock.mockClear();
    expect(await ensureGoogleFont("Example One")).toEqual(font);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("tells an unknown font apart from a service that cannot be reached", async () => {
    answer(() => new Response("", { status: 400 }));
    await expect(ensureGoogleFont("Example Two")).rejects.toMatchObject({ status: 404, key: "resume.fontNotFound" });
    answer(() => new Response("", { status: 503 }));
    await expect(ensureGoogleFont("Example Two")).rejects.toMatchObject({ status: 502 });
    answer(() => Promise.reject(new Error("offline")));
    await expect(ensureGoogleFont("Example Two")).rejects.toMatchObject({
      status: 502,
      key: "resume.fontDownloadFailed",
    });
  });

  it("only takes font names, never a path", async () => {
    await expect(ensureGoogleFont("../evil")).rejects.toMatchObject({ status: 400 });
    expect(resolveFontFile("../example-400.ttf")).toBeNull();
    expect(isValidFontValue("google:Open Sans")).toBe(true);
    expect(isValidFontValue("google:../x")).toBe(false);
  });
});
