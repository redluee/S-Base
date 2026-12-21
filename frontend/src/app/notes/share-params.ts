export interface ShareParams {
  title?: string | string[];
  text?: string | string[];
  url?: string | string[];
}

const first = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value)?.trim() ?? "";

export function shareToText(params: ShareParams): string {
  const title = first(params.title);
  const text = first(params.text);
  const url = first(params.url);
  const parts: string[] = [];
  if (title && title !== text && !text.includes(title)) parts.push(title);
  if (text) parts.push(text);
  if (url && !text.includes(url)) parts.push(url);
  return parts.join("\n");
}
