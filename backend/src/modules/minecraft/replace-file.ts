import { copyFile, mkdir, rename, rm, writeFile } from "fs/promises";
import { basename, dirname, join } from "path";

async function replaceFile(destFile: string, write: (tempFile: string) => Promise<void>) {
  const dir = dirname(destFile);
  await mkdir(dir, { recursive: true });
  const tempFile = join(dir, `.${basename(destFile)}.${crypto.randomUUID()}.tmp`);
  try {
    await write(tempFile);
    await rename(tempFile, destFile);
  } catch (err) {
    await rm(tempFile, { force: true });
    throw err;
  }
}

export function replaceWithBytes(destFile: string, bytes: ArrayBuffer) {
  return replaceFile(destFile, (tempFile) => writeFile(tempFile, Buffer.from(bytes)));
}

export function replaceWithCopy(sourceFile: string, destFile: string) {
  return replaceFile(destFile, (tempFile) => copyFile(sourceFile, tempFile));
}
