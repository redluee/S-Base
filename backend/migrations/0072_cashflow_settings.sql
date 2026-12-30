CREATE TABLE `cashflow_settings` (
	`user_id` integer PRIMARY KEY NOT NULL,
	`uses_kor` integer NOT NULL,
	FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON UPDATE no action ON DELETE cascade
);
