BEGIN;

CREATE TABLE `recipe_ingredients_new` (
	`recipe_id` integer NOT NULL,
	`ingredient_id` integer NOT NULL,
	`quantity` real,
	`unit` text,
	`sort_order` integer DEFAULT 0 NOT NULL,
	`is_optional` integer DEFAULT false NOT NULL,
	PRIMARY KEY(`recipe_id`, `ingredient_id`),
	FOREIGN KEY (`recipe_id`) REFERENCES `recipes`(`recipe_id`) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (`ingredient_id`) REFERENCES `ingredients`(`ingredient_id`) ON UPDATE no action ON DELETE cascade
);

INSERT INTO `recipe_ingredients_new` (`recipe_id`, `ingredient_id`, `quantity`, `unit`, `sort_order`, `is_optional`)
SELECT `recipe_id`, `ingredient_id`, `quantity`, `unit`, `sort_order`, `is_optional` FROM `recipe_ingredients`;

DROP TABLE `recipe_ingredients`;

ALTER TABLE `recipe_ingredients_new` RENAME TO `recipe_ingredients`;

COMMIT;
