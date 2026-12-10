// Owner: slice A (catalogue). Final shape from the foundation.
import { notFound } from "next/navigation";
import { isValidTconst } from "@backend/shared/movies";
import { notFoundOn404, serverApi } from "@/lib/server-api";
import { MovieDetailClient } from "./detail-client";

export default async function MovieDetailPage({ params }: { params: Promise<{ tconst: string }> }) {
  const { tconst } = await params;
  if (!isValidTconst(tconst)) notFound();
  const movie = await notFoundOn404(serverApi.movies.movie(tconst));
  return (
    <div className="mx-auto w-full max-w-[1120px] pb-[calc(120px+env(safe-area-inset-bottom))] lg:px-6 lg:pt-6">
      <MovieDetailClient movie={movie} />
    </div>
  );
}
