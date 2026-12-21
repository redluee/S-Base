import { NextResponse } from "next/server";
import type { NextRequest } from "next/server";
import { cfEmailOf, SESSION_COOKIE } from "@/lib/backend";
import { PROTECTED_PATH_PREFIXES } from "@/lib/modules";
import { loginPath, RETURN_TO_HEADER } from "@/lib/login-redirect";
import { getAbsoluteUrl } from "@/lib/request-url";

function isProtected(pathname: string): boolean {
  return PROTECTED_PATH_PREFIXES.some((prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`));
}

function cfExchange(request: NextRequest, redirect: string) {
  const url = getAbsoluteUrl("/api/auth/cf-exchange", request);
  url.searchParams.set("redirect", redirect);
  return NextResponse.redirect(url);
}

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const hasSession = !!request.cookies.get(SESSION_COOKIE)?.value;
  const cfEmail = cfEmailOf(request.headers);

  if (pathname === "/") return cfEmail && !hasSession ? cfExchange(request, "/dashboard") : NextResponse.next();
  if (!isProtected(pathname)) return NextResponse.next();
  if (hasSession) {
    const headers = new Headers(request.headers);
    headers.set(RETURN_TO_HEADER, pathname + search);
    return NextResponse.next({ request: { headers } });
  }
  if (cfEmail) return cfExchange(request, pathname + search);
  return NextResponse.redirect(getAbsoluteUrl(loginPath(pathname + search), request));
}

export const config = {
  matcher: ["/((?!api|_next/static|_next/image|favicon.ico|icon.svg|apple-icon.png|.*\\.[a-z0-9]+$).*)"],
};
