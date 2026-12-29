"use client";

import { useState, useEffect } from "react";
import { useParams } from "next/navigation";
import { FOLDER_TYPES, type FolderType } from "@backend/shared/minecraft";
import { api, type McFileInfo, type McServer } from "@/lib/api";
import { useActionError } from "@/lib/use-action-error";
import { InlineAlert } from "@/components/ui/inline-alert";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { formatFileSize } from "../../file-size";
import { t } from "@/lib/lang";
import { Loader2, ArrowLeft, Upload as UploadIcon, Trash2, Folder, Copy } from "lucide-react";
import { Button } from "@/components/ui/button";
import Link from "next/link";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import {
  AlertDialogRoot,
  AlertDialogPopup,
  AlertDialogTitle,
  AlertDialogDescription,
  AlertDialogActions,
  AlertDialogClose,
} from "@/components/ui/alert-dialog";


export default function FileManagerPage() {
  const params = useParams<{ slug: string }>();
  const slug = params?.slug || "";

  const [tab, setTab] = useState<FolderType>("mods");
  const [files, setFiles] = useState<McFileInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [uploading, setUploading] = useState(false);
  const [uploadProgress, setUploadProgress] = useState<{ current: number; total: number } | null>(null);
  const [duplicateDialogState, setDuplicateDialogState] = useState<{
    duplicates: File[];
    nonDuplicates: File[];
    allFiles: File[];
  } | null>(null);
  const [servers, setServers] = useState<McServer[]>([]);
  const [sourceSlug, setSourceSlug] = useState("");
  const [sourceFiles, setSourceFiles] = useState<McFileInfo[]>([]);
  const [selectedSourceFile, setSelectedSourceFile] = useState("");
  const [copying, setCopying] = useState(false);
  const { error, report, clear } = useActionError();
  const [notice, setNotice] = useState<string | null>(null);
  const { confirm, dialog } = useConfirm();

  const refreshFiles = (tName: FolderType) => {
    if (!slug) return;
    setLoading(true);
    api.minecraft.servers.files.list(slug, tName).then(setFiles).catch((e) => {
      report(e, "minecraft.loadFailed");
      setFiles([]);
    }).finally(() => {
      setLoading(false);
    });
  };

  useEffect(() => {
    api.minecraft.servers.list().then(setServers).catch((e) => report(e, "minecraft.loadFailed"));
  }, [report]);

  useEffect(() => {
    if (!slug) return;
    api.minecraft.servers.files.list(slug, tab).then(setFiles).catch((e) => {
      report(e, "minecraft.loadFailed");
      setFiles([]);
    }).finally(() => {
      setLoading(false);
    });
  }, [slug, tab, report]);

  useEffect(() => {
    if (!sourceSlug) {
      return;
    }
    api.minecraft.servers.files.list(sourceSlug, tab).then((res) => {
      setSourceFiles(res);
      setSelectedSourceFile("");
    }).catch((e) => {
      report(e, "minecraft.loadFailed");
      setSourceFiles([]);
      setSelectedSourceFile("");
    });
  }, [sourceSlug, tab, report]);

  const handleSourceSlugChange = (val: string) => {
    setSourceSlug(val);
    if (!val) {
      setSourceFiles([]);
      setSelectedSourceFile("");
    }
  };

  const executeUpload = async (fileList: File[]) => {
    if (fileList.length === 0 || !slug) return;
    setUploading(true);
    setUploadProgress({ current: 0, total: fileList.length });
    clear();
    setNotice(null);
    try {
      const res = await api.minecraft.servers.files.upload(
        slug,
        tab,
        fileList,
        (current, total) => setUploadProgress({ current, total })
      );
      if (res.errors && res.errors.length > 0) {
        setNotice(
          `${t("Uploaded")} ${res.count}/${fileList.length}. ${res.errors.length} ${t("failed")}: ` +
            res.errors.map((err) => `${err.file}: ${err.error}`).join(", ")
        );
      }
      refreshFiles(tab);
    } catch (err: unknown) {
      report(err, "minecraft.actionFailed");
    } finally {
      setUploading(false);
      setUploadProgress(null);
    }
  };

  const handleUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const selected = e.target.files;
    if (!selected || selected.length === 0 || !slug) return;
    const fileList = Array.from(selected);
    e.target.value = "";

    const existingNames = new Set(files.map((f) => f.name.toLowerCase()));
    const duplicates = fileList.filter((f) => existingNames.has(f.name.toLowerCase()));
    const nonDuplicates = fileList.filter((f) => !existingNames.has(f.name.toLowerCase()));

    if (duplicates.length > 0) {
      setDuplicateDialogState({
        duplicates,
        nonDuplicates,
        allFiles: fileList,
      });
    } else {
      executeUpload(fileList);
    }
  };

  const handleReplaceDuplicates = () => {
    if (!duplicateDialogState) return;
    const filesToUpload = duplicateDialogState.allFiles;
    setDuplicateDialogState(null);
    executeUpload(filesToUpload);
  };

  const handleSkipDuplicates = () => {
    if (!duplicateDialogState) return;
    const filesToUpload = duplicateDialogState.nonDuplicates;
    setDuplicateDialogState(null);
    if (filesToUpload.length === 0) {
      setNotice(t("No new files to upload."));
      return;
    }
    executeUpload(filesToUpload);
  };

  const handleDelete = async (filename: string) => {
    if (!slug || !(await confirm(t("Delete") + " " + filename + "?"))) return;
    try {
      await api.minecraft.servers.files.delete(slug, tab, filename);
      refreshFiles(tab);
    } catch (e: unknown) {
      report(e, "minecraft.actionFailed");
    }
  };

  const handleCopy = async () => {
    if (!slug || !sourceSlug || !selectedSourceFile) return;
    setCopying(true);
    try {
      await api.minecraft.servers.files.copy(slug, tab, sourceSlug, selectedSourceFile);
      setSelectedSourceFile("");
      refreshFiles(tab);
    } catch (e: unknown) {
      report(e, "minecraft.actionFailed");
    } finally {
      setCopying(false);
    }
  };

  return (
    <div className="p-4 sm:p-6 max-w-5xl mx-auto space-y-6">
      {dialog}
      <InlineAlert>{error ?? notice}</InlineAlert>
      <div className="flex items-center gap-4 mb-6">
        <Link href={`/games/minecraft/${slug}`} aria-label={t("Back")} className="flex size-11 items-center justify-center rounded-lg bg-zinc-900 hover:bg-zinc-800 text-zinc-400 transition-colors">
          <ArrowLeft className="size-5" />
        </Link>
        <div>
          <h1 className="font-display text-2xl font-black text-zinc-100 flex items-center gap-2">
            <Folder className="size-6 text-brand" />
            {t("File Manager")}
          </h1>
          <p className="text-sm text-zinc-400">{slug}</p>
        </div>
      </div>

      <div className="flex items-center gap-2 border-b border-white/10 pb-4">
        {FOLDER_TYPES.map((tName) => (
          <button
            key={tName}
            onClick={() => setTab(tName)}
            aria-pressed={tab === tName}
            className={`min-h-11 px-4 py-2 rounded-lg text-sm font-semibold transition-colors ${tab === tName ? "bg-brand text-zinc-950" : "bg-zinc-900 text-zinc-400 hover:text-zinc-200"}`}
          >
            {t(tName.charAt(0).toUpperCase() + tName.slice(1))}
          </button>
        ))}
      </div>

      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <label className="flex min-h-11 items-center gap-2 px-4 py-2 rounded-lg bg-zinc-800 hover:bg-zinc-700 text-sm font-semibold cursor-pointer transition-colors w-fit has-focus-visible:ring-3 has-focus-visible:ring-ring/50">
          {uploading ? <Loader2 className="size-4 animate-spin" /> : <UploadIcon className="size-4" />}
          {uploadProgress ? `${t("Uploading files...")} (${uploadProgress.current}/${uploadProgress.total})` : t("Upload files")}
          <input type="file" multiple className="sr-only" onChange={handleUpload} disabled={uploading} />
        </label>
        
        <div className="flex flex-wrap items-center gap-2">
          <Select value={sourceSlug} onValueChange={(v) => handleSourceSlugChange(v ?? "")}>
            <SelectTrigger aria-label={t("Copy from server")} className="w-[180px]">
              <SelectValue placeholder={t("Copy from server")} />
            </SelectTrigger>
            <SelectContent>
              {servers.filter(s => s.slug !== slug).map(s => (
                <SelectItem key={s.slug} value={s.slug}>{s.displayName}</SelectItem>
              ))}
            </SelectContent>
          </Select>

          {sourceSlug && sourceFiles.length > 0 && (
            <>
              <Select value={selectedSourceFile} onValueChange={(v) => setSelectedSourceFile(v ?? "")}>
                <SelectTrigger aria-label={t("Select file")} className="w-[200px]">
                  <SelectValue placeholder={t("Select file")} />
                </SelectTrigger>
                <SelectContent>
                  {sourceFiles.map(sf => (
                    <SelectItem key={sf.name} value={sf.name}>{sf.name}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
              <Button size="sm" onClick={handleCopy} disabled={!selectedSourceFile || copying} className="bg-brand text-zinc-950 font-bold hover:bg-brand/90">
                {copying ? <Loader2 className="size-4 animate-spin" /> : <Copy className="size-4 mr-1.5" />}
                {t("Copy")}
              </Button>
            </>
          )}
        </div>
      </div>

      <div className="bg-zinc-900 border border-white/10 rounded-2xl overflow-hidden">
        {loading ? (
          <div className="p-12 text-center text-zinc-500">{t("Loading...")}</div>
        ) : files.length === 0 ? (
          <div className="p-12 text-center text-zinc-500">{t("No files yet.")}</div>
        ) : (
          <table className="w-full table-fixed text-sm text-left">
            <thead className="bg-zinc-950/50 text-zinc-400 text-xs">
              <tr>
                <th className="px-4 sm:px-6 py-3 font-semibold">{t("Name")}</th>
                <th className="hidden sm:table-cell w-28 px-6 py-3 font-semibold">{t("Size")}</th>
                <th className="hidden sm:table-cell w-48 px-6 py-3 font-semibold">{t("Modified")}</th>
                <th className="w-20 px-4 py-3 font-semibold text-right"><span className="sr-only">{t("Actions")}</span></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/5">
              {files.map((f) => {
                const modified = f.modified ? new Date(f.modified).toLocaleString("nl-NL", { dateStyle: "short", timeStyle: "short" }) : "-";
                return (
                  <tr key={f.name} className="hover:bg-zinc-800/50">
                    <td className="px-4 sm:px-6 py-3 font-medium text-zinc-200 break-words">
                      {f.name}
                      <span className="mt-0.5 block text-xs font-normal text-zinc-400 sm:hidden">
                        {formatFileSize(f.size)} • {modified}
                      </span>
                    </td>
                    <td className="hidden sm:table-cell px-6 py-3 text-zinc-400" title={typeof f.size === "number" ? `${f.size.toLocaleString("nl-NL")} bytes` : undefined}>{formatFileSize(f.size)}</td>
                    <td className="hidden sm:table-cell px-6 py-3 text-zinc-400">{modified}</td>
                    <td className="px-4 py-1 text-right">
                      <Button size="icon" variant="ghost" className="size-11 text-red-400 hover:bg-red-500/20" aria-label={`${t("Delete")}: ${f.name}`} onClick={() => handleDelete(f.name)}>
                        <Trash2 className="size-4" />
                      </Button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </div>

      <AlertDialogRoot
        open={duplicateDialogState !== null}
        onOpenChange={(open) => {
          if (!open) setDuplicateDialogState(null);
        }}
      >
        <AlertDialogPopup>
          <AlertDialogTitle className="text-zinc-100 font-bold text-lg">
            {duplicateDialogState && duplicateDialogState.duplicates.length === 1
              ? t("Duplicate file detected")
              : t("Duplicate files detected")}
          </AlertDialogTitle>
          <AlertDialogDescription className="text-sm text-zinc-400 mt-2 space-y-3">
            <p>
              {duplicateDialogState && duplicateDialogState.duplicates.length === 1
                ? t("The following file already exists on the server. What would you like to do?")
                : t("The following files already exist on the server. What would you like to do?")}
            </p>
            <div className="max-h-36 overflow-y-auto bg-black/40 border border-white/10 rounded-lg p-3 text-xs text-zinc-300 font-mono divide-y divide-white/5">
              {duplicateDialogState?.duplicates.map((f) => (
                <div key={f.name} className="py-1 flex items-center justify-between">
                  <span className="truncate pr-2">{f.name}</span>
                  <span className="text-zinc-500 shrink-0">{formatFileSize(f.size)}</span>
                </div>
              ))}
            </div>
          </AlertDialogDescription>
          <AlertDialogActions className="mt-6 flex flex-wrap items-center justify-end gap-2">
            <AlertDialogClose
              render={
                <Button variant="ghost" className="text-zinc-400 hover:text-zinc-200">
                  {t("Cancel")}
                </Button>
              }
            />
            <Button
              variant="outline"
              onClick={handleSkipDuplicates}
              className="border-white/10 text-zinc-300 hover:bg-zinc-800"
            >
              {duplicateDialogState?.duplicates.length === 1
                ? t("Skip duplicate")
                : t("Skip duplicates")}
            </Button>
            <Button
              onClick={handleReplaceDuplicates}
              className="bg-brand text-zinc-950 font-bold hover:bg-brand/90"
            >
              {t("Replace existing")}
            </Button>
          </AlertDialogActions>
        </AlertDialogPopup>
      </AlertDialogRoot>
    </div>
  );
}
