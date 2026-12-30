CREATE TABLE `sports` (
	`sport_id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`user_id` integer NOT NULL,
	`name` text NOT NULL,
	`icon` text NOT NULL,
	`hidden` integer DEFAULT false NOT NULL,
	`created_at` text DEFAULT CURRENT_TIMESTAMP NOT NULL,
	FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON UPDATE no action ON DELETE cascade
);
--> statement-breakpoint
CREATE INDEX `sports_user` ON `sports` (`user_id`);--> statement-breakpoint
INSERT INTO `sports` (`user_id`, `name`, `icon`)
SELECT `user_id`, CASE `sport` WHEN 'volleyball' THEN 'Volleybal' WHEN 'padel' THEN 'Padel' WHEN 'tennis' THEN 'Tennis' WHEN 'football' THEN 'Voetbal' WHEN 'hockey' THEN 'Hockey' WHEN 'running' THEN 'Hardlopen' WHEN 'cycling' THEN 'Fietsen' WHEN 'swimming' THEN 'Zwemmen' WHEN 'climbing' THEN 'Klimmen' WHEN 'other' THEN 'Andere sport' ELSE `sport` END, CASE `sport` WHEN 'volleyball' THEN 'volleyball' WHEN 'padel' THEN 'padel' WHEN 'tennis' THEN 'tennis' WHEN 'football' THEN 'football' WHEN 'hockey' THEN 'hockey' WHEN 'running' THEN 'run' WHEN 'cycling' THEN 'bike' WHEN 'swimming' THEN 'swimming' WHEN 'climbing' THEN 'climbing' WHEN 'other' THEN 'other' ELSE 'other' END
FROM `sport_activities`
GROUP BY `user_id`, `sport`
ORDER BY `user_id`, MIN(`activity_id`);--> statement-breakpoint
CREATE TABLE `__new_sport_activities` (
	`activity_id` integer PRIMARY KEY AUTOINCREMENT NOT NULL,
	`user_id` integer NOT NULL,
	`date` text NOT NULL,
	`sport_id` integer NOT NULL,
	`created_at` text DEFAULT CURRENT_TIMESTAMP NOT NULL,
	FOREIGN KEY (`user_id`) REFERENCES `users`(`user_id`) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (`sport_id`) REFERENCES `sports`(`sport_id`) ON UPDATE no action ON DELETE cascade
);--> statement-breakpoint
INSERT INTO `__new_sport_activities` (`activity_id`, `user_id`, `date`, `sport_id`, `created_at`)
SELECT `a`.`activity_id`, `a`.`user_id`, `a`.`date`, `s`.`sport_id`, `a`.`created_at`
FROM `sport_activities` AS `a`
JOIN `sports` AS `s` ON `s`.`user_id` = `a`.`user_id`
	AND `s`.`name` = CASE `a`.`sport` WHEN 'volleyball' THEN 'Volleybal' WHEN 'padel' THEN 'Padel' WHEN 'tennis' THEN 'Tennis' WHEN 'football' THEN 'Voetbal' WHEN 'hockey' THEN 'Hockey' WHEN 'running' THEN 'Hardlopen' WHEN 'cycling' THEN 'Fietsen' WHEN 'swimming' THEN 'Zwemmen' WHEN 'climbing' THEN 'Klimmen' WHEN 'other' THEN 'Andere sport' ELSE `a`.`sport` END;--> statement-breakpoint
DROP TABLE `sport_activities`;--> statement-breakpoint
ALTER TABLE `__new_sport_activities` RENAME TO `sport_activities`;--> statement-breakpoint
CREATE UNIQUE INDEX `sport_activities_day` ON `sport_activities` (`user_id`,`date`,`sport_id`);
