CREATE TABLE `user_appearance` (
	`user_id` integer PRIMARY KEY NOT NULL,
	`theme` text NOT NULL,
	`accents` text NOT NULL,
	FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON UPDATE no action ON DELETE cascade
);
