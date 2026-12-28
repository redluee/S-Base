import { Elysia } from "elysia";

export const photosWorkerRoutes = new Elysia().group("/api/photos/worker", (app) => app);
