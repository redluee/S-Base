import { notesActionsNl } from "./notes-lang/actions";
import { notesAttachmentsNl } from "./notes-lang/attachments";
import { notesCoreNl } from "./notes-lang/core";
import { notesHabitsNl } from "./notes-lang/habits";
import { notesKnowledgeNl } from "./notes-lang/knowledge";
import { notesImportsNl } from "./notes-lang/imports";
import { notesMeetingsNl } from "./notes-lang/meetings";
import { notesPagesNl } from "./notes-lang/pages";
import { notesShortcutsNl } from "./notes-lang/shortcuts";
import { notesSpacesNl } from "./notes-lang/spaces";
import { notesSyncNl } from "./notes-lang/sync";
import { notesTimelineNl } from "./notes-lang/timeline";
import { notesTrashNl } from "./notes-lang/trash";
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
  ...notesAttachmentsNl,
  ...notesTrashNl,
  ...notesHabitsNl,
};
