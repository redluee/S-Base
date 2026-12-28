/** Read on the server too, so hidden amounts never flash on screen while the page loads. */
export const HIDE_AMOUNTS_COOKIE = "sbase_hide_amounts";
const ONE_YEAR_SECONDS = 31_536_000;

export function rememberHideAmounts(hidden: boolean): void {
  document.cookie = `${HIDE_AMOUNTS_COOKIE}=${hidden ? 1 : 0}; path=/; max-age=${ONE_YEAR_SECONDS}; samesite=lax`;
}
