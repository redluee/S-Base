import { Elysia } from "elysia";
import { photosAuth } from "../context";

export const photosRoutes = new Elysia().group("/api/photos", (app) => app.use(photosAuth));
