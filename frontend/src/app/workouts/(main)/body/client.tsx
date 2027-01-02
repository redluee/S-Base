/* eslint-disable @next/next/no-img-element */
"use client";

import { today as todayDate } from "@backend/shared/dates";
import { useState } from "react";
import { api, apiErrorMessage } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { MeasurementPhoto } from "@backend/types/workout";
import { WorkoutPageHeader } from "@/app/workouts/page-header";
import { Plus, Scale, Trash2, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { ConfirmDialog, useConfirm } from "@/components/ui/confirm-dialog";
import { BodyChart } from "./body-chart";
import { BodyEditCard } from "./body-edit-card";
import { BodyLogCard } from "./body-log-card";
import { BodySummaryCards } from "./body-summary-cards";
import { usePhotoUpload } from "./use-photo-upload";
import {
  EMPTY_FORM,
  calculateBMI,
  formFromLog,
  formToPayload,
  getAutofilledHeight,
  hasCircumferences,
  parseNumberInput,
  type ChartTab,
  type FormValues,
  type Measurement,
} from "./body-utils";

const PHOTO_BUTTON =
  "flex size-11 cursor-pointer items-center justify-center rounded-full border border-border bg-card text-muted-foreground transition-colors";

const newestFirst = (logs: Measurement[]) =>
  [...logs].sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime());

export function BodyClient({ initialLogs }: { initialLogs: Measurement[] }) {
  const [logs, setLogs] = useState<Measurement[]>(() => newestFirst(initialLogs));

  const [editingId, setEditingId] = useState<number | null>(null); // null, 0 for new, or measurementId for editing
  const [formDate, setFormDate] = useState("");
  const [form, setForm] = useState<FormValues>(EMPTY_FORM);
  const [showBodyCircumferences, setShowBodyCircumferences] = useState(false);

  const [isSaving, setIsSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [pendingDeleteLogId, setPendingDeleteLogId] = useState<number | null>(null);
  const [deletingLog, setDeletingLog] = useState(false);

  const [activePhoto, setActivePhoto] = useState<MeasurementPhoto | null>(null);
  const { confirm, dialog: confirmDialog } = useConfirm();

  const [chartTab, setChartTab] = useState<ChartTab>("weight");

  const fetchLogs = () => {
    api.measurements
      .list()
      .then((data) => setLogs(newestFirst(data)))
      .catch((err) => setActionError(apiErrorMessage(err, "Loading measurements failed. Try again.")));
  };

  const { uploadingLogId, uploadProgress, uploadStage, optimisticPhotoUrl, handlePhotoUpload, handleDeletePhoto } =
    usePhotoUpload(fetchLogs, setActionError);

  async function askDeletePhoto(photoId: number) {
    if (!(await confirm(t("workout.body.photoDeleteConfirm")))) return;
    setActivePhoto(null);
    await handleDeletePhoto(photoId);
  }

  const handleFieldChange = (key: keyof FormValues, value: string) => {
    setForm((prev) => {
      const next = { ...prev, [key]: value };
      if (key === "weight" || key === "bodyFat") {
        const weightNum = parseNumberInput(next.weight);
        const fatPctNum = parseNumberInput(next.bodyFat);
        next.fatMass =
          weightNum !== null && fatPctNum !== null ? ((weightNum * fatPctNum) / 100).toFixed(1) : "";
      }
      return next;
    });
  };

  const populateFormFieldsFromLog = (log: Measurement) => {
    setForm(formFromLog(log));
    setShowBodyCircumferences(hasCircumferences(log));
  };

  const handleDateChange = (date: string) => {
    setFormDate(date);
    setSaveError(null);
    if (editingId !== 0) return;
    const existing = logs.find((l) => l.date === date && l.measurementId !== editingId);
    if (existing) {
      populateFormFieldsFromLog(existing);
    } else {
      setForm((prev) => ({ ...prev, height: getAutofilledHeight(date, logs) }));
    }
  };

  const handleNewEntry = () => {
    setSaveError(null);
    const today = todayDate();
    setFormDate(today);

    const existing = logs.find((l) => l.date === today);
    if (existing) {
      setEditingId(existing.measurementId);
      populateFormFieldsFromLog(existing);
    } else {
      setEditingId(0);
      setForm({ ...EMPTY_FORM, height: getAutofilledHeight(today, logs) });
      setShowBodyCircumferences(false);
    }
  };

  const handleEditEntry = (log: Measurement) => {
    setSaveError(null);
    setEditingId(log.measurementId);
    setFormDate(log.date);
    populateFormFieldsFromLog(log);
  };

  const handleCancelEdit = () => {
    setEditingId(null);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!formDate) return;
    if (editingId && logs.some((l) => l.date === formDate && l.measurementId !== editingId)) {
      setSaveError(t("A measurement already exists for this date."));
      return;
    }

    setIsSaving(true);
    setSaveError(null);
    try {
      const data = { date: formDate, ...formToPayload(form) };

      if (editingId) {
        await api.measurements.update(editingId, data);
      } else {
        await api.measurements.save(data);
      }
      setEditingId(null);
      fetchLogs();
    } catch (err) {
      console.error("Failed to save log:", err);
      setSaveError(apiErrorMessage(err, "Failed to save measurement. Please try again."));
    } finally {
      setIsSaving(false);
    }
  };

  const handleDeleteLog = async (id: number) => {
    setDeletingLog(true);
    setActionError(null);
    try {
      await api.measurements.delete(id);
      if (editingId === id) {
        setEditingId(null);
      }
      fetchLogs();
    } catch (err) {
      console.error("Failed to delete log:", err);
      setActionError(t("Measurement deletion failed. Try again."));
    } finally {
      setDeletingLog(false);
      setPendingDeleteLogId(null);
    }
  };

  const displayLogs: Measurement[] = editingId === 0 ? [
    {
      measurementId: 0,
      userId: 0,
      date: formDate,
      ...formToPayload(form),
      createdAt: "",
      photos: []
    },
    ...logs
  ] : logs;

  const latestLog = logs.length > 0 ? logs[0] : null;
  const latestBmi = latestLog ? calculateBMI(latestLog.weight, latestLog.height) : null;


  return (
    <>
      <div className="w-full max-w-4xl mx-auto px-4 sm:px-6 py-6">
        <div className="mb-6">
          <WorkoutPageHeader title={t("Body")} current="body" />
        </div>


        <BodySummaryCards latestLog={latestLog} latestBmi={latestBmi} logCount={logs.length} />

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          <section className="lg:col-span-7 flex flex-col gap-5 order-2 lg:order-1">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-medium text-muted-foreground">
                {t("Log book")}
              </h2>
              <Button 
                onClick={handleNewEntry} 
                disabled={editingId === 0}
                className="bg-brand text-zinc-900 hover:bg-brand-hover font-medium text-sm rounded-full min-h-11 px-5 flex items-center gap-1.5 cursor-pointer"
              >
                <Plus className="size-3.5" />
                {t("Meting")}
              </Button>
            </div>

            {actionError && (
              <p role="alert" className="rounded-lg bg-destructive/10 ring-1 ring-destructive/20 px-3 py-2 text-sm text-destructive break-words">
                {actionError}
              </p>
            )}

            {displayLogs.length === 0 ? (
              <div className="rounded-[1.75rem] bg-card ring-1 ring-white/[0.06] p-12 text-center text-muted-foreground">
                <Scale className="size-12 mx-auto mb-3 opacity-20 text-brand" />
                <p className="font-medium text-sm">{t("No measurements logged yet.")}</p>
              </div>
            ) : (
              <div className="flex flex-col gap-4">
                {displayLogs.map((log) =>
                  editingId === log.measurementId ? (
                    <BodyEditCard
                      key={log.measurementId}
                      form={form}
                      formDate={formDate}
                      onDateChange={handleDateChange}
                      onFieldChange={handleFieldChange}
                      showBodyCircumferences={showBodyCircumferences}
                      setShowBodyCircumferences={setShowBodyCircumferences}
                      saveError={saveError}
                      isSaving={isSaving}
                      onSubmit={handleSave}
                      onCancel={handleCancelEdit}
                    />
                  ) : (
                    <BodyLogCard
                      key={log.measurementId}
                      log={log}
                      onEdit={handleEditEntry}
                      onDelete={setPendingDeleteLogId}
                      onViewPhoto={setActivePhoto}
                      onDeletePhoto={(photoId) => void askDeletePhoto(photoId)}
                      onUpload={handlePhotoUpload}
                      uploadingLogId={uploadingLogId}
                      optimisticPhotoUrl={optimisticPhotoUrl}
                      uploadStage={uploadStage}
                      uploadProgress={uploadProgress}
                    />
                  )
                )}
              </div>
            )}

          </section>

          <section className="lg:col-span-5 flex flex-col gap-5 order-1 lg:order-2">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-medium text-muted-foreground">
                {t("Statistics & Progress")}
              </h2>
            </div>

            <div className="flex gap-1.5 overflow-x-auto">
              {[
                { id: "weight", label: t("Weight") },
                { id: "fat", label: t("Fat%") },
                { id: "muscle", label: t("Mass") },
                { id: "bmi", label: "BMI" },
              ].map((tab) => {
                const isActive = chartTab === tab.id;
                return (
                  <button 
                    key={tab.id}
                    onClick={() => setChartTab(tab.id as "weight" | "fat" | "muscle" | "bmi")}
                    className={`m-[2px] inline-flex items-center gap-1 rounded-full px-4 min-h-11 text-xs sm:text-sm font-medium transition-all cursor-pointer ${
                      isActive 
                        ? "bg-white/10 text-foreground" 
                        : "text-muted-foreground hover:text-foreground hover:bg-white/[0.06]"
                    }`}
                  >
                    {tab.label}
                  </button>
                );
              })}
            </div>

            <BodyChart logs={logs} chartTab={chartTab} />
          </section>

        </div>
      </div>

      {activePhoto && (
        <ModalOverlay
          open
          onClose={() => setActivePhoto(null)}
          label={t("Measurement large view")}
          dark
          backdropClassName="bg-background/90 backdrop-blur-md"
        >
          <div className="absolute top-6 right-6 flex gap-2">
            <button
              type="button"
              onClick={() => void askDeletePhoto(activePhoto.photoId)}
              className={cn(PHOTO_BUTTON, "hover:text-destructive")}
              aria-label={t("Delete photo")}
            >
              <Trash2 className="size-5" />
            </button>
            <button type="button" onClick={() => setActivePhoto(null)} className={cn(PHOTO_BUTTON, "hover:text-foreground")} aria-label={t("Sluiten")}>
              <X className="size-5" />
            </button>
          </div>
          <div className="max-w-4xl max-h-[85vh] overflow-hidden rounded-xl border border-border bg-card">
            <img src={activePhoto.filePath} alt={t("workout.body.photoLarge")} className="max-w-full max-h-[85vh] object-contain mx-auto" />
          </div>
          {confirmDialog}
        </ModalOverlay>
      )}
      {!activePhoto && confirmDialog}

      <ConfirmDialog
        open={pendingDeleteLogId !== null}
        title={t("Are you sure you want to delete this log?")}
        description={t("The measurement and its photos are permanently removed.")}
        cancelLabel={t("Cancel")}
        confirmLabel={t("Delete")}
        tone="destructive"
        busy={deletingLog}
        onCancel={() => setPendingDeleteLogId(null)}
        onConfirm={() => {
          if (pendingDeleteLogId !== null) handleDeleteLog(pendingDeleteLogId);
        }}
      />
    </>
  );
}
