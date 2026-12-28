import { WorkoutExercises } from "./workout-exercises";
import { WorkoutMeasurements } from "./workout-measurements";
import { WorkoutRecords } from "./workout-records";
import { WorkoutSessions } from "./workout-sessions";
import { WorkoutStats } from "./workout-stats";
import { WorkoutSuggestions } from "./workout-suggestions";
import { WorkoutTemplates } from "./workout-templates";

export {
  idParams,
  measurementSaveBody,
  measurementUpdateBody,
  sessionCompleteBody,
  sessionCreateBody,
  sessionUpdateBody,
  templateCreateBody,
  templateUpdateBody,
} from "./workout-schemas";

export class WorkoutService {
  readonly templates = new WorkoutTemplates();
  readonly sessions = new WorkoutSessions(this.templates);
  readonly exercises = new WorkoutExercises();
  readonly stats = new WorkoutStats();
  readonly records = new WorkoutRecords();
  readonly suggestions = new WorkoutSuggestions();
  readonly measurements = new WorkoutMeasurements();
}
