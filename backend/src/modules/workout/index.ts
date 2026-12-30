import { WorkoutActivity } from "./workout-activity";
import { WorkoutExercises } from "./workout-exercises";
import { WorkoutMeasurements } from "./workout-measurements";
import { WorkoutRecords } from "./workout-records";
import { WorkoutSessions } from "./workout-sessions";
import { WorkoutSports } from "./workout-sports";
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
  sportBody,
  templateCreateBody,
  templateUpdateBody,
} from "./workout-schemas";

export class WorkoutService {
  readonly templates = new WorkoutTemplates();
  readonly sessions = new WorkoutSessions(this.templates);
  readonly exercises = new WorkoutExercises();
  readonly sports = new WorkoutSports();
  readonly activity = new WorkoutActivity(this.sports);
  readonly stats = new WorkoutStats();
  readonly records = new WorkoutRecords();
  readonly suggestions = new WorkoutSuggestions();
  readonly measurements = new WorkoutMeasurements();
}
