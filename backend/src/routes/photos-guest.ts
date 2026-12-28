import { Elysia } from "elysia";

export const photosGuestRoutes = new Elysia().group("/api/photos-guest/:token", (app) => app);
