import { APP_TIME_ZONE } from "@backend/shared/dates";

const hourFormat = new Intl.DateTimeFormat("en-GB", { timeZone: APP_TIME_ZONE, hour: "2-digit", hourCycle: "h23" });
const dateFormat = new Intl.DateTimeFormat("nl-NL", {
  timeZone: APP_TIME_ZONE,
  weekday: "long",
  day: "numeric",
  month: "long",
});

export function greetingKey(now: Date): string {
  const hour = Number(hourFormat.format(now));
  if (hour < 6) return "dashboard.greeting.night";
  if (hour < 12) return "dashboard.greeting.morning";
  if (hour < 18) return "dashboard.greeting.afternoon";
  return "dashboard.greeting.evening";
}

export function longDate(now: Date): string {
  const text = dateFormat.format(now);
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** Usernames are often lowercase logins; greet with a capital. */
export function displayName(username: string): string {
  return username.charAt(0).toUpperCase() + username.slice(1);
}
