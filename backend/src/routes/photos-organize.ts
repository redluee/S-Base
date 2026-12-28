import { Elysia } from "elysia";
import { photosAuth } from "../context";

export const photosOrganizeRoutes = new Elysia().group("/api/photos", (app) => app.use(photosAuth));
