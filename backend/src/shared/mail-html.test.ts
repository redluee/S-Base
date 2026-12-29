import { describe, expect, it } from "bun:test";
import { textToHtml } from "./mail-html";

const link = (href: string, label = href) => `<a href="${href}">${label}</a>`;

describe("textToHtml", () => {
  it("escapes the text and keeps line breaks", () => {
    expect(textToHtml("<b>A & 'B'</b>\nC")).toBe("&lt;b&gt;A &amp; &#39;B&#39;&lt;/b&gt;<br>C");
  });

  it("links addresses without the punctuation around them", () => {
    expect(textToHtml("Zie https://example.com/a?b=1&c=2.")).toBe(`Zie ${link("https://example.com/a?b=1&amp;c=2")}.`);
    expect(textToHtml("(zie www.example.nl/pad?x=1)")).toBe(
      `(zie ${link("https://www.example.nl/pad?x=1", "www.example.nl/pad?x=1")})`,
    );
    expect(textToHtml("https://example.com/a_(b), en")).toBe(`${link("https://example.com/a_(b)")}, en`);
  });

  it("links a mail address as a whole", () => {
    expect(textToHtml("Mail info@example.com.")).toBe(`Mail ${link("mailto:info@example.com", "info@example.com")}.`);
  });

  it("leaves names, files and sentences without a space alone", () => {
    for (const text of ["J.A.Jansen B.V.", "factuur-12.pdf", "Klaar.Met", "1.250,00", "example.community"]) {
      expect(textToHtml(text)).toBe(text);
    }
  });

  it("cannot be used to leave the attribute", () => {
    expect(textToHtml(`https://example.com/"onclick="x`)).toBe(`${link("https://example.com/")}&quot;onclick=&quot;x`);
  });
});
