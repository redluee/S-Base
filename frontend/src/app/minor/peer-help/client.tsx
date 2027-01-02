"use client";

import { toExternalHref } from "@/lib/uri";
import { normalizeSearchString } from "@backend/shared/search";
import { useState } from "react";
import { Plus, Trash2, Edit2, ExternalLink, Search } from "lucide-react";
import { t } from "@/lib/lang";
import { api, type MinorPeerHelp, type MinorSprint } from "@/lib/api";
import { useActionError } from "@/lib/use-action-error";
import { ActionErrorScope } from "@/components/ui/action-error";
import { PeerHelpModal } from "@/app/minor/peer-help-modal";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { useServerState } from "@/lib/use-server-state";

interface MinorPeerHelpClientProps {
  initialPeerHelp: MinorPeerHelp[];
  initialSprints: MinorSprint[];
}

export function MinorPeerHelpClient({ initialPeerHelp, initialSprints: sprints }: MinorPeerHelpClientProps) {
  const actionError = useActionError();
  const { report } = actionError;
  const { confirm, dialog } = useConfirm();
  const [peerHelpList, setPeerHelpList] = useServerState<MinorPeerHelp[]>(initialPeerHelp);
  const [searchQuery, setSearchQuery] = useState("");
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingEntry, setEditingEntry] = useState<MinorPeerHelp | null>(null);


  function openCreateModal() {
    setEditingEntry(null);
    setIsModalOpen(true);
  }

  function openEditModal(entry: MinorPeerHelp) {
    setEditingEntry(entry);
    setIsModalOpen(true);
  }

  function handleSaved(saved: MinorPeerHelp) {
    setPeerHelpList((prev) =>
      prev.some((p) => p.id === saved.id) ? prev.map((p) => (p.id === saved.id ? saved : p)) : [saved, ...prev],
    );
  }

  async function handleDelete(id: number) {
    if (!(await confirm(t("Weet je zeker dat je deze registratie wilt verwijderen?")))) return;
    try {
      await api.minor.peerHelp.delete(id);
      setPeerHelpList((prev) => prev.filter((p) => p.id !== id));
    } catch (err) {
      report(err, "minor.actionFailed");
    }
  }

  const query = normalizeSearchString(searchQuery);
  const rows = peerHelpList
    .filter((item) => [item.peerName, item.description, item.links ?? ""].some((text) => normalizeSearchString(text).includes(query)))
    .map((item) => ({ item, sprintName: sprints.find((sprint) => sprint.id === item.sprintId)?.name }));
  const emptyText = t(query ? "minor.peerHelpNoMatch" : "Geen kennisdeling geregistreerd.");
  const rowActions = (item: MinorPeerHelp) => (
    <RowActions subject={item.peerName} onEdit={() => openEditModal(item)} onDelete={() => handleDelete(item.id)} />
  );

  return (
    <ActionErrorScope state={actionError} className="max-w-6xl mx-auto px-4 sm:px-6 py-8 space-y-6">
      {dialog}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="font-display text-3xl sm:text-4xl text-white tracking-tight">
            {t("Kennisdeling & Hulp")}
          </h1>
          <p className="text-sm text-zinc-400 mt-1">
            {t("Registreer ondersteuning aan medestudenten en kennisdelingsactiviteiten (LU 5).")}
          </p>
        </div>

        <button
          onClick={openCreateModal}
          title={t("Nieuwe hulp registratie")}
          aria-label={t("Nieuwe hulp registratie")}
          className="max-sm:min-h-11 max-sm:min-w-11 max-sm:justify-center max-sm:shrink-0 flex items-center gap-1.5 px-3.5 sm:px-4 py-2 rounded-lg text-xs font-semibold bg-brand text-zinc-950 hover:bg-brand-hover hover:shadow-[0_0_1.5rem_color-mix(in_oklab,var(--sb-glow)_30%,transparent)] transition-all cursor-pointer self-start sm:self-auto"
        >
          <Plus className="size-4" />
          <span className="hidden sm:inline">{t("Nieuwe hulp registratie")}</span>
          <span className="sm:hidden">{t("Nieuwe registratie")}</span>
        </button>
      </div>

      <div className="relative max-w-md">
        <Search className="size-4 absolute left-3 top-1/2 -translate-y-1/2 text-zinc-500" />
        <input aria-label={t("Zoek op naam, omschrijving of link...")}
          type="text"
          placeholder={t("Zoek op naam, omschrijving of link...")}
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          className="max-sm:min-h-11 w-full bg-zinc-900 border border-white/10 rounded-xl pl-9 pr-4 py-2 text-white text-xs placeholder-zinc-500 focus:outline-none focus:border-brand"
        />
      </div>

      <div className="rounded-2xl border border-white/10 bg-zinc-900/60 overflow-hidden text-xs">
        <div className="block md:hidden divide-y divide-white/5">
          {rows.length === 0 && <div className="py-12 text-center text-zinc-400 italic">{emptyText}</div>}
          {rows.map(({ item, sprintName }) => (
            <div key={item.id} className="space-y-2.5 p-4">
              <div className="flex items-center justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  <span className="truncate text-sm font-semibold text-white">{item.peerName}</span>
                  {sprintName && (
                    <span className="shrink-0 rounded border border-white/5 bg-zinc-800 px-2 py-0.5 font-mono text-[10px] text-zinc-300">
                      {sprintName}
                    </span>
                  )}
                </div>
                <span className="shrink-0 font-mono text-[11px] text-zinc-400">{item.date}</span>
              </div>

              <p className="leading-relaxed break-words text-zinc-300">{item.description}</p>

              <div className="flex items-center justify-between gap-2 border-t border-white/5 pt-1">
                {item.links ? (
                  <EvidenceLink href={item.links} text={t("Link naar bewijs")} />
                ) : (
                  <span className="text-[11px] text-zinc-500 italic">{t("Geen link")}</span>
                )}
                {rowActions(item)}
              </div>
            </div>
          ))}
        </div>

        <div className="hidden md:block overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-white/10 bg-zinc-950/80 text-zinc-400 font-semibold">
                <th className="py-3 px-4 w-28">{t("Datum")}</th>
                <th className="py-3 px-4 w-44">{t("Naam medestudent")}</th>
                <th className="py-3 px-4">{t("Toelichting geboden hulp")}</th>
                <th className="py-3 px-4 w-36">{t("Sprint")}</th>
                <th className="py-3 px-4 w-44">{t("Links")}</th>
                <th className="py-3 px-4 w-24"><span className="sr-only">{t("Acties")}</span></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/5">
              {rows.length === 0 && (
                <tr>
                  <td colSpan={6} className="py-12 text-center text-zinc-400 italic">
                    {emptyText}
                  </td>
                </tr>
              )}
              {rows.map(({ item, sprintName }) => (
                <tr key={item.id} className="transition-colors hover:bg-zinc-900/80">
                  <td className="px-4 py-3.5 font-mono text-zinc-400">{item.date}</td>
                  <td className="px-4 py-3.5 font-semibold wrap-anywhere text-white">{item.peerName}</td>
                  <td className="max-w-md px-4 py-3.5 wrap-anywhere text-zinc-300">{item.description}</td>
                  <td className="px-4 py-3.5 font-mono text-zinc-300">{sprintName ?? "-"}</td>
                  <td className="px-4 py-3.5">{item.links ? <EvidenceLink href={item.links} text={item.links} /> : "-"}</td>
                  <td className="px-4 py-3.5">{rowActions(item)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {isModalOpen && (
        <PeerHelpModal entry={editingEntry} sprints={sprints} onClose={() => setIsModalOpen(false)} onSaved={handleSaved} />
      )}
    </ActionErrorScope>
  );
}

function EvidenceLink({ href, text }: { href: string; text: string }) {
  return (
    <a
      href={toExternalHref(href)}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex min-h-11 max-w-xs min-w-0 items-center gap-1.5 text-sky-400 hover:underline md:min-h-0"
    >
      <ExternalLink className="size-3 shrink-0" />
      <span className="truncate">{text}</span>
    </a>
  );
}

function RowActions({ subject, onEdit, onDelete }: { subject: string; onEdit: () => void; onDelete: () => void }) {
  const base = "flex size-11 cursor-pointer items-center justify-center rounded transition-colors hover:bg-zinc-800 md:size-8";
  return (
    <div className="flex shrink-0 items-center justify-end">
      <button
        type="button"
        onClick={onEdit}
        className={`max-sm:flex max-sm:size-11 max-sm:items-center max-sm:justify-center ${base} text-zinc-400 hover:text-white`}
        title={t("Bewerken")}
        aria-label={`${t("Bewerken")}: ${subject}`}
      >
        <Edit2 className="size-3.5" />
      </button>
      <button
        type="button"
        onClick={onDelete}
        className={`max-sm:flex max-sm:size-11 max-sm:items-center max-sm:justify-center ${base} text-zinc-500 hover:text-red-400`}
        title={t("Verwijderen")}
        aria-label={`${t("Verwijderen")}: ${subject}`}
      >
        <Trash2 className="size-3.5" />
      </button>
    </div>
  );
}
