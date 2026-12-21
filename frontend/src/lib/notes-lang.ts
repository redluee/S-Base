import { notesActionsNl } from "./notes-lang/actions";
import { notesCoreNl } from "./notes-lang/core";
import { notesImportsNl } from "./notes-lang/imports";
import { notesTimelineNl } from "./notes-lang/timeline";

export const notesNl: Record<string, string> = { ...notesCoreNl, ...notesTimelineNl, ...notesImportsNl, ...notesActionsNl };
