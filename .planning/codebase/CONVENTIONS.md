---
last_mapped_commit: 9ac52b175bcbddb70464a8327c216238ed3799a2
last_mapped_at: 2026-12-29
---
# Coding Conventions

**Analysis Date:** 2026-12-29

The rules are in `AGENTS.md` ("Key conventions" and "Development rules"). This file only shows what they look like in code. The reference module is `recipes`.

## A route

```typescript
.put("/:id", ({ params: { id }, body }) => recipes.catalog.update(id, body), {
  params: idParams,
  body: t.Object({ name: t.Optional(t.String()), ...recipeFields }),
})
```

No `try`/`catch`, no `Response`, no logic. The service throws, the central `onError` answers.

## An error

```typescript
throw new ConflictError("cashflow.clientHasInvoices", { count });
```

Backend: a key and optional details. Frontend: the key exists in a lang file with the same placeholders, and is shown with `apiErrorMessage(err, fallbackKey)`.

## Several writes

Writes that belong together run in `db.transaction(...)`, synchronously (`bun:sqlite` has no async transactions). Remove or write files after the transaction succeeded.

## A field that may be emptied

`undefined` means "leave as it is", `null` means "clear". A route that accepts both uses `t.Optional(t.Nullable(...))`, and the form sends `null` for an empty field.

## Naming

- Files kebab-case, functions and variables camelCase, types PascalCase, constants of a module UPPER_SNAKE_CASE.
- Booleans read as a question: `isPaused`, `hasModule`, `canOpen`.
- Tables are named as they are in the database (`usermodulepermissions`); do not rename them.

## Comments

Backend: none. Frontend: only why something is the way it is, never what the code does.

## Style

Biome formats the backend (2 spaces, 120 columns, double quotes, semicolons). ESLint guards the frontend, including the React rules on effects and refs: solve such an error, do not silence it.
