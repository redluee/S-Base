import type { UploadInput } from "./upload-types";

export function fromFileList(files: FileList | File[]): UploadInput[] {
  return [...files].map((file) => {
    const path = file.webkitRelativePath;
    const folder = path.includes("/") ? path.slice(0, path.lastIndexOf("/")) : undefined;
    return { file, folder };
  });
}

const fileOf = (entry: FileSystemFileEntry) => new Promise<File>((resolve, reject) => entry.file(resolve, reject));

async function childrenOf(entry: FileSystemDirectoryEntry): Promise<FileSystemEntry[]> {
  const reader = entry.createReader();
  const all: FileSystemEntry[] = [];
  for (;;) {
    const batch = await new Promise<FileSystemEntry[]>((resolve, reject) => reader.readEntries(resolve, reject));
    if (batch.length === 0) return all;
    all.push(...batch);
  }
}

async function walk(entry: FileSystemEntry, folder: string | undefined, out: UploadInput[]): Promise<void> {
  if (entry.name.startsWith(".")) return;
  if (entry.isFile) {
    out.push({ file: await fileOf(entry as FileSystemFileEntry), folder });
    return;
  }
  const path = folder ? `${folder}/${entry.name}` : entry.name;
  for (const child of await childrenOf(entry as FileSystemDirectoryEntry)) await walk(child, path, out);
}

export async function fromDrop(data: DataTransfer): Promise<UploadInput[]> {
  const entries = [...data.items].map((item) => item.webkitGetAsEntry?.()).filter((entry) => entry != null);
  if (entries.length === 0) return fromFileList(data.files);
  const out: UploadInput[] = [];
  for (const entry of entries) await walk(entry, undefined, out);
  return out;
}
