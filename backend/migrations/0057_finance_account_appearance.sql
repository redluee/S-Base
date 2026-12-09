ALTER TABLE finance_accounts ADD COLUMN display_name TEXT CHECK (display_name IS NULL OR length(trim(display_name)) BETWEEN 1 AND 30);
--> statement-breakpoint
ALTER TABLE finance_accounts ADD COLUMN shape TEXT CHECK (shape IS NULL OR shape IN (
  'piggy',
  'cap',
  'coin',
  'note',
  'invoice',
  'hand',
  'wallet',
  'card',
  'house',
  'case'
));
--> statement-breakpoint
ALTER TABLE finance_accounts ADD COLUMN color TEXT CHECK (color IS NULL OR color IN (
  'green',
  'lime',
  'yellow',
  'orange',
  'pink',
  'violet',
  'blue',
  'cyan'
));
--> statement-breakpoint
UPDATE finance_accounts SET shape = CASE icon
  WHEN 'wallet' THEN 'wallet'
  WHEN 'landmark' THEN 'house'
  WHEN 'piggy-bank' THEN 'piggy'
  WHEN 'credit-card' THEN 'card'
  WHEN 'banknote' THEN 'note'
  WHEN 'coins' THEN 'coin'
  WHEN 'circle-dollar-sign' THEN 'coin'
  WHEN 'euro' THEN 'coin'
  WHEN 'badge-dollar-sign' THEN 'coin'
  WHEN 'vault' THEN 'piggy'
  WHEN 'house' THEN 'house'
  WHEN 'building' THEN 'house'
  WHEN 'building-2' THEN 'house'
  WHEN 'key-round' THEN 'house'
  WHEN 'car' THEN 'case'
  WHEN 'bike' THEN 'case'
  WHEN 'train-front' THEN 'case'
  WHEN 'plane' THEN 'case'
  WHEN 'ship' THEN 'case'
  WHEN 'fuel' THEN 'invoice'
  WHEN 'shopping-bag' THEN 'card'
  WHEN 'shopping-cart' THEN 'card'
  WHEN 'gift' THEN 'hand'
  WHEN 'heart' THEN 'hand'
  WHEN 'star' THEN 'piggy'
  WHEN 'gem' THEN 'coin'
  WHEN 'crown' THEN 'coin'
  WHEN 'trophy' THEN 'piggy'
  WHEN 'target' THEN 'piggy'
  WHEN 'flag' THEN 'piggy'
  WHEN 'briefcase' THEN 'case'
  WHEN 'graduation-cap' THEN 'cap'
  WHEN 'book-open' THEN 'cap'
  WHEN 'laptop' THEN 'case'
  WHEN 'smartphone' THEN 'card'
  WHEN 'camera' THEN 'wallet'
  WHEN 'music' THEN 'wallet'
  WHEN 'gamepad-2' THEN 'wallet'
  WHEN 'dumbbell' THEN 'wallet'
  WHEN 'utensils' THEN 'invoice'
  WHEN 'coffee' THEN 'invoice'
  WHEN 'wine' THEN 'invoice'
  WHEN 'palmtree' THEN 'case'
  WHEN 'tent' THEN 'case'
  WHEN 'mountain' THEN 'case'
  WHEN 'sun' THEN 'case'
  WHEN 'moon' THEN 'wallet'
  WHEN 'leaf' THEN 'piggy'
  WHEN 'shield-check' THEN 'piggy'
  WHEN 'wrench' THEN 'invoice'
  ELSE NULL
END
WHERE icon IS NOT NULL;
