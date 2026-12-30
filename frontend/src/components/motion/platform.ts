export function isIOS(browser: { userAgent: string; maxTouchPoints: number }): boolean {
  return /iPhone|iPad|iPod/.test(browser.userAgent) || (/Macintosh/.test(browser.userAgent) && browser.maxTouchPoints > 1);
}

/** Whether a field that can bring up the on-screen keyboard has the focus. */
export function isTyping(): boolean {
  const active = document.activeElement;
  return active instanceof HTMLElement && active.matches("input, textarea, [contenteditable]");
}
