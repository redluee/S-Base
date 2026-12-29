"use client";

import { api, type MinorSprintFull } from "@/lib/api";
import { downloadBlob } from "@/lib/download";

export async function logboekOwner(): Promise<{ baseName: string; portfolioUrl: string | null }> {
  const [{ user }, settings] = await Promise.all([api.me(), api.minor.settings.get()]);
  const name = settings.lastName ? `${user.username}_${settings.lastName}` : user.username;
  return { baseName: `Integraal_Sprint_Logboek_${name}`, portfolioUrl: settings.portfolioUrl ?? null };
}

/** The PDF and Excel libraries are several times the size of a page, so they only load when they are needed. */
async function buildLogboek(format: "pdf" | "xlsx", sprints: MinorSprintFull[], portfolioUrl: string | null) {
  if (format === "pdf") return (await import("./pdf/portfolio-pdf")).buildLogboekPdfBlob(sprints, portfolioUrl);
  return (await import("./excel/workbook")).generateIntegraalSprintLogboekBlob(sprints, portfolioUrl);
}

export async function downloadLogboek(format: "pdf" | "xlsx", sprints: MinorSprintFull[], customName?: string) {
  const { baseName, portfolioUrl } = await logboekOwner();
  const name = (customName?.trim() || baseName).replace(/\.(pdf|xlsx)$/i, "");
  const blob = await buildLogboek(format, sprints, portfolioUrl);
  downloadBlob(blob, `${name}.${format}`);
}

export async function copySprintJson(sprintId: number): Promise<void> {
  const data = await api.minor.sprints.exportJson(sprintId);
  await navigator.clipboard.writeText(JSON.stringify(data, null, 2));
}

export async function downloadSprintsJson(sprintIds: number[], filename: string): Promise<void> {
  const data = await Promise.all(sprintIds.map((id) => api.minor.sprints.exportJson(id)));
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: "application/json;charset=utf-8" });
  downloadBlob(blob, filename.toLowerCase().replace(/[^a-z0-9_.-]/g, "_"));
}
