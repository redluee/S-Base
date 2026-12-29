# Momenten (`photos`)

Photo and video library that replaces Google Photos and OneDrive for images. Originals stay untouched on disk; the web
only loads derived twins. Photos are grouped into nameable events on a timeline. Faces and search run on the server.

## Decisions

- Permission `photos`, UI title "Momenten", route `/photos`. Everything is private per user; sharing is per event only.
- Originals live in `PHOTOS_DIR/<userId>/<yyyy>/<mm>/<yyyy-mm-dd>_<id>.<ext>` and are never modified. Derived files live in
  `PHOTOS_CACHE_DIR` and embeddings in `PHOTOS_INDEX_PATH`; both can be rebuilt from the originals.
- If `PHOTOS_DIR` is set explicitly and missing (disk not mounted) every write answers 503; the directory is never created.
- `takenAt` is local wall-clock time `YYYY-MM-DDTHH:MM:SS` without a zone. All other timestamps are ISO UTC.
- Trash keeps 30 days, then originals and derived files are removed and a tombstone stops the phone from uploading it again.
- Guests open a link behind Cloudflare Access (the owner adds them there) and need no S-Base account. The page always asks
  their name before they can add photos.
- The Android app backs up chosen folders, uploads hand-picked or shared photos, and never sends the same content twice. It does not browse the library. iPhone formats (HEIC, HEVC, Live Photos) work through the web upload.
- No burst selection, no yearbook, no generative editing, no public feeds.
- InsightFace is the face model (private use); model code sits behind one Python interface so it can be replaced.

## Parts

| Part | Where |
|---|---|
| Shared rules | `backend/src/shared/photos.ts` |
| Types (API contract) | `backend/src/types/photos.ts` |
| Schema | `backend/src/db/schema/photos.ts`, migration `0065` |
| Service | `backend/src/modules/photos/` |
| Routes | `backend/src/routes/photos.ts`, `photos-organize.ts`, `photos-worker.ts`, `photos-guest.ts` |
| Worker | `photos-worker/` (Python, own systemd user service) |
| Web | `frontend/src/app/photos/`, guest page `frontend/src/app/m/[token]/` |
| Android | `android/` |

## API

JSON unless stated. Types are in `types/photos.ts`. Session cookie with `photos` permission unless stated. `Success` is
`{ success: true }`. Another user's id answers 404.

### Library (`routes/photos.ts`)
- `GET /api/photos/assets?cursor&limit&eventId&placeId&personId&favorite&month&everydayStart&everydayEnd&noPlace` → `PhotoPage`, newest first,
  not deleted, not `hiddenByLive`. `month` is `YYYY-MM`. `everydayStart/End` select assets without a confirmed or suggested event in that period.
- `GET /api/photos/assets/:id` → `PhotoDetail`
- `PATCH /api/photos/assets/:id` `{ takenAt?, favorite? }` → `PhotoDetail`
- `POST /api/photos/assets/bulk` `{ ids, action: "favorite"|"unfavorite"|"trash"|"restore"|"purge"|"moveToEvent"|"setPlace", eventId?, placeId? }` → `{ count }`.
  `moveToEvent` with `eventId: null` removes them from their event; it sets `eventByUser`. `setPlace` sets `placeByUser`; null clears it.
- `GET /api/photos/assets/:id/file/:variant` → bytes. `thumb|screen|video|live|original`. Supports `Range`, `ETag`, immutable private caching for
  derived files; `?download=1` sends an attachment with the original name. Falls back `404` when a derived file is not there yet.
- `GET /api/photos/months` → `PhotoMonth[]`; `GET /api/photos/years` → `PhotoYear[]`
- `GET /api/photos/trash` → `PhotoPage`; `DELETE /api/photos/trash` empties it → `{ count }`
- `GET /api/photos/status` → `PhotoStatus`; `POST /api/photos/jobs/retry` → `{ count }` (failed jobs back to queued)

### Upload (session cookie, or device token as `Authorization: Bearer`)
- `POST /api/photos/uploads/check` `{ hashes: string[] (max 1000) }` → `{ known: string[] }` (assets, trashed ones and tombstones)
- `POST /api/photos/uploads` `{ name, size, sha256?, modifiedAt?, folder?, eventId?, manual? }` → `PhotoUploadStart`. `manual: true` (hand-picked in the app) accepts a file again that was deleted on the server; automatic backup never does. Calling again with the same user, name, size and sha256 resumes.
- `PUT /api/photos/uploads/:id?offset=N` raw bytes (max `PHOTO_CHUNK_BYTES`) → `{ offset }`. A wrong offset answers 409 with the right `offset`.
- `GET /api/photos/uploads/:id` → `{ offset }`
- `POST /api/photos/uploads/:id/finish` → `PhotoUploadDone`. The server hashes the file; a mismatch with `sha256` answers 409 and drops the upload.
- `DELETE /api/photos/uploads/:id` → `Success`. Stale uploads are removed after 7 days.

### Devices
- `POST /api/photos/devices/pairing` (session) → `{ code, expiresAt }` (8 characters, 10 minutes, one use, stored hashed)
- `POST /api/photos/devices/claim` (no auth, rate limited) `{ code, name }` → `{ token, deviceId, username }`
- `GET /api/photos/devices` → `PhotoDevice[]`; `DELETE /api/photos/devices/:id` → `Success`
- `GET /api/photos/devices/me` (device token) → `{ deviceId, username, freeBytes }`

### Worker (`routes/photos-worker.ts`, `Authorization: Bearer PHOTOS_WORKER_TOKEN`, 503 when unset)
- `POST /api/photos/worker/claim` `{ types: PhotoJobType[], limit }` → `{ jobs: PhotoWorkerJob[] }`; locks 15 minutes (videos 6 hours), highest priority first.
- `POST /api/photos/worker/jobs/:id/derive|faces|embed` with `PhotoDeriveResult|PhotoFacesResult|PhotoEmbedResult` → `Success`. Embeddings are base64 float32 little endian, normalised.
- `POST /api/photos/worker/jobs/:id/fail` `{ error, permanent? }` → `Success`; 3 attempts, then `failed`.
- `derive` queues `faces` and `embed` on success. Face crops are written by the worker as `face_<index>.webp` next to the twins; the backend renames them to `face_<faceId>.webp`.
- The worker serves `POST http://127.0.0.1:3003/embed-text` `{ text }` → `{ embedding, model }` to the backend (`PHOTOS_WORKER_URL`).

### Organising (`routes/photos-organize.ts`)
- `GET /api/photos/timeline?cursor` → `PhotoTimeline`: suggested and confirmed events plus everyday stretches between them, newest first, up to 8 previews each.
- `GET /api/photos/events/:id` → `PhotoEvent`; `POST /api/photos/events` `{ title, assetIds }`; `PATCH /api/photos/events/:id` `{ title?, coverId?, status? }` → `PhotoEvent`
- `DELETE /api/photos/events/:id` → `Success` (photos stay). `POST /api/photos/events/:id/merge` `{ otherId }`; `POST /api/photos/events/:id/split` `{ at }` → `PhotoEvent[]`
- `GET /api/photos/flashbacks?date=YYYY-MM-DD` → `PhotoFlashback[]`
- `GET /api/photos/places` → `PhotoMapPlace[]`; `GET /api/photos/places/search?q` → `PhotoPlace[]` (own places first, then GeoNames cities; `id: null` until used);
  `POST /api/photos/places` `{ name, country?, lat?, lon?, custom }` → `PhotoPlace` (reuses an identical one); `PATCH|DELETE /api/photos/places/:id`
- `GET /api/photos/people?hidden` → `PhotoPerson[]`; `PATCH /api/photos/people/:id` `{ name?, hidden?, coverFaceId? }`; `POST /api/photos/people/:id/merge` `{ otherId }` → `PhotoPerson`
- `GET /api/photos/people/review?skip=id,id` → `{ questions: PhotoFaceReview[], remaining }` (the next 8, so the web can show them without waiting); `POST /api/photos/faces/:id/answer` `{ personId, same: boolean }` → `Success`;
  `PUT /api/photos/faces/:id/person` `{ personId? , name? }` (null clears) → `Success`; `GET /api/photos/faces/:id/image` → webp
- `GET /api/photos/search?q&limit` → `{ assets: PhotoAsset[], chips: { kind: "color"|"person"|"place"|"event"|"kind"|"date"|"content", label }[], semantic: boolean }`
- `GET /api/photos/events/:id/share` → `PhotoShare | null`; `PUT` `{ allowUpload, allowDownload, expires: boolean }` → `PhotoShare` (creates or updates); `DELETE` revokes; `POST .../share/renew` new token

### Guests (`routes/photos-guest.ts`, no S-Base session, 22+ character random token, expired or revoked answers 404, rate limited)
- `GET /api/photos-guest/:token` → `PhotoGuestEvent`; `GET .../assets?cursor` → `PhotoPage` (no location, no people, no file name)
- `GET .../assets/:id/file/:variant` → bytes; `original` and `?download=1` only with `allowDownload`. Location metadata must not leak: without the owner's own session, downloads send the `screen`/`video` twin unless the original is known to have no location.
- `POST .../uploads` `{ guestName, name, size, sha256? }`, `PUT .../uploads/:id?offset`, `POST .../uploads/:id/finish`: same protocol, `source: "guest"`, stored for the owner in that event.

## Behaviour

**Events.** Clustering runs after `derive` jobs settle, over assets without `eventByUser` and outside confirmed events. "Home" is the most common area
(about 25 km) over the last 2 years of photos. Trip: consecutive photos more than 60 km from home, joined over gaps up to 5 days as long as no photo near home lies in between, and at least 5 photos.
Occasion: at least 12 photos within a 10 hour run with gaps up to 3 hours, near home. Titles come from place and date ("Rome", "Avond in Utrecht" is composed on the
frontend from data, the backend stores the place name or an empty title). Suggestions change until the user confirms, dismisses or edits one; confirmed events are never changed
automatically, except that new photos inside their period and area join. Dismissed events do not come back.

**Flashbacks.** Same calendar day in earlier years (window of 3 days when the day itself has fewer than 3 photos), plus confirmed events that started in this week in earlier years.
The web shows them as full-screen stories.

**Faces.** Detection, alignment and embedding by the worker. The backend assigns: compare with every confirmed face of each person (top-k mean, not one average), require a margin over the
runner-up, and hold small, blurred or turned faces to a stricter threshold. Uncertain faces go to review instead of being guessed. The limit for assigning without asking (0.40, poor faces 0.50) was chosen from 587 answered faces:
none matched a wrong person at that score. Only confirmed faces count as references, so a wrong automatic match does not spread. Rejections are permanent. Two faces in one photo are never the same person.
Every answer re-runs matching for the unassigned faces. Correctness beats coverage.

**Search.** The query is parsed for colours, dates, people, places, events and kinds in Dutch and English; the rest goes to the multilingual image model. Without the worker, labels and names still work (`semantic: false`).

**Live photos.** A HEIC/JPEG and MOV with the same `contentId` become one asset with `liveVideoId`. Pixel motion photos embed the video in the JPEG; the worker extracts it to `live.mp4`.

**Privacy.** Twins carry no metadata. No image, face or query leaves the server.
