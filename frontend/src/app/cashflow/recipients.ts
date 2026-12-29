const ADDRESS = /^[^\s@<>]+@[^\s@<>]+\.[^\s@<>]+$/;

/** The address itself, also from "Naam <naam@bedrijf.nl>". */
const addressIn = (recipient: string) => /^[^<>@]+<([^<>]+)>$/.exec(recipient)?.[1] ?? recipient;

/** One or more mail addresses, with a comma or semicolon in between. Null when one of them is no address. */
export function readRecipients(text: string): string | null {
  const recipients = text.split(/[,;]/).map((part) => part.trim()).filter(Boolean);
  const valid = recipients.length > 0 && recipients.every((recipient) => ADDRESS.test(addressIn(recipient)));
  return valid ? recipients.join(", ") : null;
}
