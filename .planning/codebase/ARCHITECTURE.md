---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# Architecture

**Analysis Date:** 2026-12-29

A modular monolith: one backend process, one frontend process, one SQLite file.

```
Browser ──► Next.js (:3000) ──┬─ server components: lib/server-api.ts ──► backend (:3001)
   │                          └─ /api/* rewrite ───────────────────────► backend (:3001)
   └─ client components: lib/api/*  ──► /api/*
                                                   backend: routes ► services ► Drizzle ► sbase.db
```

## Backend

- `src/index.ts` builds the app: CORS, security headers, health check, the central `onError`, all route files, and the start of the schedulers (backup, idle Minecraft servers, planned shutdown, Discord bot).
- `src/context.ts` creates one instance of every service and the auth plugins. `sessionAuth` gives a route the user of the session, `createAuthPlugin("recipes")` also demands the permission.
- A route file declares schemas and calls the service. A service (`modules/<name>/index.ts`) composes topic classes as readonly properties. Services do not know about HTTP.
- Errors are typed (`utils/errors.ts`) and carry an i18n key; `onError` turns them into `{ error: key }` with the right status. In production every other error is a plain 500 and one JSON line in the log.
- Migrations (`db/migrate.ts`) run each file in one transaction and record it, so a failed file leaves nothing behind.

## Frontend

- `proxy.ts` sends a visitor without a session to the login page or to the Cloudflare exchange, and passes the requested address on so an expired session returns there.
- `components/module-shell.tsx` is the layout of every module: it fetches the user, checks the permission once, and renders the header.
- `page.tsx` fetches on the server and passes the data to `client.tsx`.
- Data from props that the client also changes goes through `useServerState` (`lib/use-server-state.ts`), so a refresh replaces it. Forms that must keep what is being typed use `key={dataKey(data)}` or stay out of it.
- `components/refresh-on-back.tsx` asks for new data after the back and forward button, because Next then shows a cached page.

## Whose page is it

The session cookie is shared by all tabs. A tab that was opened as one user can therefore send a write with the cookie of another. `components/page-user.tsx` records the user a page was rendered for, every client request sends it as `x-page-user` (`backend/src/shared/session.ts`), and the backend answers 409 `auth.userChanged` when it differs. The page then shows a notice with a reload button. Requests without the header are not checked.

## Offline

Lists, Todo and an active workout keep working without a connection.

- **Lists and Todo** show a change at once and queue it. `lib/offline-storage.ts` is the storage per user, `lib/offline-queue.ts` the queue: every change has a key, tabs only touch their own changes, and a new tab takes over what it finds. Network errors, 408, 425, 429, 5xx and a changed user keep the queue; other 4xx drop that one change and show the error. An expired session clears the cached data but keeps the queue for the next login of the same user.
- **Workouts** store the whole session per user (`app/workouts/session/offline-workout.ts`) and send it when possible. Conflicts within a device are merged per set; between devices the last one wins.

## Constraints

- Data is per user, except recipes and wines, which everyone with the permission shares.
- Cookies are httpOnly, valid for 7 days, and secure in production.
- Uploads are private: `routes/uploads.ts` checks the module that owns the filename prefix, and some modules also the owner of the record.
- A link that a user enters is only fetched through `modules/lists/link-*.ts`, which refuses private addresses and connects to the address it checked.
