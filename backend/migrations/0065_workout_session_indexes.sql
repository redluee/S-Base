CREATE INDEX IF NOT EXISTS `session_exercises_session` ON `session_exercises` (`session_id`);
CREATE INDEX IF NOT EXISTS `session_sets_exercise` ON `session_sets` (`session_exercise_id`);
