import { notesActionsNl } from "./notes-lang/actions";
import { notesCoreNl } from "./notes-lang/core";
import { notesKnowledgeNl } from "./notes-lang/knowledge";
import { notesImportsNl } from "./notes-lang/imports";
import { notesMeetingsNl } from "./notes-lang/meetings";
import { notesPagesNl } from "./notes-lang/pages";
import { notesShortcutsNl } from "./notes-lang/shortcuts";
import { notesSpacesNl } from "./notes-lang/spaces";
import { notesSyncNl } from "./notes-lang/sync";
import { notesTimelineNl } from "./notes-lang/timeline";
import { notesTopicsNl } from "./notes-lang/topics";

export const notesNl: Record<string, string> = {
  ...notesCoreNl,
  ...notesTimelineNl,
  ...notesImportsNl,
  ...notesActionsNl,
  ...notesMeetingsNl,
  ...notesShortcutsNl,
  ...notesSpacesNl,
  ...notesPagesNl,
  ...notesKnowledgeNl,
  ...notesSyncNl,
  ...notesTopicsNl,
};
