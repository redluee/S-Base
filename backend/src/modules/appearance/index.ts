import { eq } from "drizzle-orm";
import db from "../../db/client";
import { userAppearance } from "../../db/schema";
import { type Appearance, type AppearanceChange, DEFAULT_APPEARANCE, mergeAppearance } from "../../shared/appearance";

export class AppearanceService {
  get(userId: number): Appearance {
    const row = db.select().from(userAppearance).where(eq(userAppearance.userId, userId)).get();
    return row ? { theme: row.theme, accents: row.accents } : DEFAULT_APPEARANCE;
  }

  update(userId: number, change: AppearanceChange): Appearance {
    return db.transaction(() => {
      const next = mergeAppearance(this.get(userId), change);
      db.insert(userAppearance)
        .values({ userId, ...next })
        .onConflictDoUpdate({ target: userAppearance.userId, set: next })
        .run();
      return next;
    });
  }
}
