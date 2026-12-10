export interface FtsTitles {
  title: string;
  originalTitle: string | null;
  titleEn: string | null;
}

export function ftsTitles(title: string, originalTitle: string, titleEn: string | null): FtsTitles {
  return {
    title,
    originalTitle: originalTitle === title ? null : originalTitle,
    titleEn: titleEn === null || titleEn === title || titleEn === originalTitle ? null : titleEn,
  };
}

export const FILL_FTS_SQL = [
  "INSERT INTO movies_fts_rows (id, tconst) SELECT row_number() OVER (ORDER BY tconst), tconst FROM movies",
  `INSERT INTO movies_fts (rowid, title, original_title, title_en)
   SELECT r.id, m.title,
     CASE WHEN m.original_title = m.title THEN NULL ELSE m.original_title END,
     CASE WHEN md.title_en IS NULL OR md.title_en = m.title OR md.title_en = m.original_title THEN NULL ELSE md.title_en END
   FROM movies_fts_rows r JOIN movies m ON m.tconst = r.tconst LEFT JOIN movie_media md ON md.tconst = r.tconst`,
];
