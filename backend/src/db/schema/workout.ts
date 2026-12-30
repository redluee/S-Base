import { DEFAULT_CATEGORY, EXERCISE_CATEGORIES, SPORT_ICONS, WORKOUT_ICONS } from "../../shared/workout";
import { index, integer, real, sqliteTable, text, uniqueIndex } from "drizzle-orm/sqlite-core";
import { sql } from "drizzle-orm";
import { users } from "./auth";

export const workoutTemplates = sqliteTable("workout_templates", {
  templateId: integer("template_id").primaryKey({ autoIncrement: true }),
  userId: integer("user_id")
    .notNull()
    .default(1)
    .references(() => users.userId, { onDelete: "cascade" }),
  name: text("name").notNull(),
  description: text("description"),
  targetMuscleGroups: text("target_muscle_groups"),
  estimatedTime: integer("estimated_time"),
  icon: text("icon", { enum: WORKOUT_ICONS }),
  sortOrder: integer("sort_order").notNull().default(0),
  createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
});

export const templateExercises = sqliteTable("template_exercises", {
  templateExerciseId: integer("template_exercise_id").primaryKey({ autoIncrement: true }),
  templateId: integer("template_id")
    .notNull()
    .references(() => workoutTemplates.templateId, { onDelete: "cascade" }),
  exerciseName: text("exercise_name").notNull(),
  sortOrder: integer("sort_order").notNull().default(0),
  category: text("category", { enum: EXERCISE_CATEGORIES }).notNull().default(DEFAULT_CATEGORY),
  defaultSets: integer("default_sets").notNull().default(3),
  defaultReps: integer("default_reps").notNull().default(10),
  defaultWeight: real("default_weight"),
  defaultDistance: real("default_distance"),
  defaultDuration: integer("default_duration"),
  defaultRpe: real("default_rpe"),
  defaultHeartRate: integer("default_heart_rate"),
  defaultRestTime: integer("default_rest_time"),
  equipment: text("equipment"),
  perSide: integer("per_side").notNull().default(0),
  isAssisted: integer("is_assisted").notNull().default(0),
});

export const workoutSessions = sqliteTable("workout_sessions", {
  sessionId: integer("session_id").primaryKey({ autoIncrement: true }),
  templateId: integer("template_id").references(() => workoutTemplates.templateId, { onDelete: "set null" }),
  userId: integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" }),
  startedAt: text("started_at").notNull().default(sql`CURRENT_TIMESTAMP`),
  completedAt: text("completed_at"),
  notes: text("notes"),
  name: text("name"),
  pausedAt: text("paused_at"),
  pausedSeconds: integer("paused_seconds").notNull().default(0),
});

export const sessionExercises = sqliteTable(
  "session_exercises",
  {
    sessionExerciseId: integer("session_exercise_id").primaryKey({ autoIncrement: true }),
    sessionId: integer("session_id")
      .notNull()
      .references(() => workoutSessions.sessionId, { onDelete: "cascade" }),
    exerciseName: text("exercise_name").notNull(),
    sortOrder: integer("sort_order").notNull().default(0),
    category: text("category", { enum: EXERCISE_CATEGORIES }).notNull().default(DEFAULT_CATEGORY),
    equipment: text("equipment"),
    perSide: integer("per_side").notNull().default(0),
    isAssisted: integer("is_assisted").notNull().default(0),
    restTime: integer("rest_time"),
  },
  (table) => [index("session_exercises_session").on(table.sessionId)],
);

export const sessionSets = sqliteTable(
  "session_sets",
  {
    setId: integer("set_id").primaryKey({ autoIncrement: true }),
    sessionExerciseId: integer("session_exercise_id")
      .notNull()
      .references(() => sessionExercises.sessionExerciseId, { onDelete: "cascade" }),
    setNumber: integer("set_number").notNull(),
    reps: integer("reps"),
    weight: real("weight"),
    distance: real("distance"),
    duration: integer("duration"),
    rpe: real("rpe"),
    heartRate: integer("heart_rate"),
    completed: integer("completed").notNull().default(0),
    editedFields: text("edited_fields"),
  },
  (table) => [index("session_sets_exercise").on(table.sessionExerciseId)],
);

export const sports = sqliteTable(
  "sports",
  {
    sportId: integer("sport_id").primaryKey({ autoIncrement: true }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    name: text("name").notNull(),
    icon: text("icon", { enum: SPORT_ICONS }).notNull(),
    hidden: integer("hidden", { mode: "boolean" }).notNull().default(false),
    createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
  },
  (table) => [index("sports_user").on(table.userId)],
);

export const sportActivities = sqliteTable(
  "sport_activities",
  {
    activityId: integer("activity_id").primaryKey({ autoIncrement: true }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    date: text("date").notNull(),
    sportId: integer("sport_id")
      .notNull()
      .references(() => sports.sportId, { onDelete: "cascade" }),
    createdAt: text("created_at").notNull().default(sql`CURRENT_TIMESTAMP`),
  },
  (table) => [uniqueIndex("sport_activities_day").on(table.userId, table.date, table.sportId)],
);
