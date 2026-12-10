import { serverApi } from "@/lib/server-api";
import { MoviesClient } from "./client";

export default async function MoviesPage() {
  const status = await serverApi.movies.status().catch(() => null);
  return (
    <div className="mx-auto w-full max-w-[1440px] px-5 pt-6 pb-[calc(120px+env(safe-area-inset-bottom))] lg:px-6 lg:pb-12">
      <MoviesClient initialStatus={status} />
    </div>
  );
}
