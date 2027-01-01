import { readdirSync } from "fs";
import { join } from "path";

const LIB = join(import.meta.dir, "../frontend/src/lib");
const OUT = join(import.meta.dir, "../mobile/core/src/main/assets/lang/web.json");

const texts: Record<string, string> = {};
for (const file of readdirSync(LIB).filter((name) => name.endsWith("-lang.ts")).sort()) {
  for (const value of Object.values(await import(join(LIB, file)))) Object.assign(texts, value);
}
const sorted = Object.fromEntries(Object.entries(texts).sort(([a], [b]) => (a < b ? -1 : 1)));
await Bun.write(OUT, `${JSON.stringify(sorted, null, 1)}\n`);
console.log(`${Object.keys(sorted).length} texts written`);
