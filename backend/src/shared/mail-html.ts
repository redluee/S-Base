const HTML_ESCAPES: Record<string, string> = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
const URL_PATTERN = "(https?://[^\\s<>\"']+)";
const EMAIL_PATTERN = "([\\w.+-]+@(?:[a-z0-9-]+\\.)+[a-z]{2,})";
const DOMAIN_PATTERN =
  "\\b((?:[a-z0-9-]+\\.)+(?:ai|app|be|com|de|dev|eu|fr|info|io|net|nl|nu|online|org|shop|uk)(?![\\w-]|\\.\\w)(?:/[^\\s<>\"']*)?)";
const LINK_PATTERN = new RegExp(`${URL_PATTERN}|${EMAIL_PATTERN}|${DOMAIN_PATTERN}`, "gi");

export function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, (c) => HTML_ESCAPES[c]);
}

function withoutClosingPunctuation(link: string): string {
  return link.replace(link.includes("(") ? /[.,;:!?]+$/ : /[.,;:!?)\]]+$/, "");
}

export function textToHtml(text: string): string {
  let html = "";
  let position = 0;
  for (const { 0: match, 1: url, 2: email, index } of text.matchAll(LINK_PATTERN)) {
    const label = withoutClosingPunctuation(match);
    const target = url ? label : `${email ? "mailto:" : "https://"}${label}`;
    html += `${escapeHtml(text.slice(position, index))}<a href="${escapeHtml(target)}">${escapeHtml(label)}</a>`;
    position = index + label.length;
  }
  return (html + escapeHtml(text.slice(position))).replace(/\n/g, "<br>");
}
