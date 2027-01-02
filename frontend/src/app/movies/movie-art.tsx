/* eslint-disable @next/next/no-img-element -- TMDB images are hotlinked as-is; next/image would proxy them through our server. */
"use client";

import { useState } from "react";
import type { TmdbImageSize } from "@backend/shared/movies";
import { artSeed, type ArtPalette, type ArtShape } from "./art-seed";
import { movieImageUrl, type MovieArtMovie } from "./movie-image";
import { cx } from "./ui";

export type MovieArtVariant = "poster" | "banner";
export type { MovieArtMovie };

const paletteClasses: Record<ArtPalette, { canvas: string; ink: string }> = {
  blue: { canvas: "bg-mov-art-blue-bg", ink: "bg-mov-art-blue" },
  pink: { canvas: "bg-mov-art-pink-bg", ink: "bg-mov-art-pink" },
  amber: { canvas: "bg-mov-art-amber-bg", ink: "bg-mov-art-amber" },
  lime: { canvas: "bg-mov-art-lime-bg", ink: "bg-mov-art-lime" },
  violet: { canvas: "bg-mov-art-violet-bg", ink: "bg-mov-art-violet" },
};

const shapeClasses: Record<ArtShape, string> = {
  circle: "rounded-full",
  square: "rounded-[14%] rotate-[14deg]",
  triangle: "[clip-path:polygon(50%_0,100%_100%,0_100%)]",
};

const layouts: Record<MovieArtVariant, { disc: string; left: string; right: string; front: string }> = {
  poster: {
    disc: "top-[42%] w-[150%]",
    left: "-left-[55%]",
    right: "left-[5%]",
    front: "top-[13%] right-[15%] w-[32%]",
  },
  banner: {
    disc: "-bottom-[95%] h-[190%]",
    left: "-left-[8%]",
    right: "right-[-6%]",
    front: "top-[20%] right-[14%] h-[26%]",
  },
};

/**
 * TMDB image for a movie, or deterministic generative art (colour + shape from a hash of the tconst) when there is
 * no image or it fails to load. Size and corner radius come from `className`; the art fills it.
 */
export function MovieArt({
  movie,
  variant = "poster",
  size,
  alt = "",
  className = "",
}: {
  movie: MovieArtMovie;
  variant?: MovieArtVariant;
  size?: TmdbImageSize;
  /** Empty (decorative) by default, because the title is shown next to the art. */
  alt?: string;
  className?: string;
}) {
  const url = movieImageUrl(movie, size ?? (variant === "poster" ? "w342" : "w1280"));
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const showImage = url !== null && failedUrl !== url;
  const seed = artSeed(movie.tconst);
  const palette = paletteClasses[seed.palette];
  const layout = layouts[variant];
  return (
    <div data-theme="dark" className={cx("relative isolate shrink-0 overflow-hidden", palette.canvas, className)}>
      {showImage ? (
        <img
          src={url}
          alt={alt}
          aria-hidden={alt ? undefined : true}
          loading="lazy"
          decoding="async"
          referrerPolicy="no-referrer"
          onError={() => setFailedUrl(url)}
          className="absolute inset-0 size-full object-cover"
        />
      ) : (
        <div aria-hidden="true" className="absolute inset-0">
          <span
            className={cx("absolute aspect-square rounded-full opacity-40", palette.ink, layout.disc, seed.mirrored ? layout.left : layout.right)}
          />
          <span className={cx("absolute aspect-square", palette.ink, shapeClasses[seed.shape], layout.front)} />
        </div>
      )}
    </div>
  );
}
