CREATE TABLE IF NOT EXISTS photo_places (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	name text NOT NULL,
	country text,
	lat real,
	lon real,
	custom integer DEFAULT false NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_events (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	title text NOT NULL,
	title_by_user integer DEFAULT false NOT NULL,
	status text DEFAULT 'suggested' NOT NULL,
	start_at text NOT NULL,
	end_at text NOT NULL,
	cover_id text,
	created_at text NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_shares (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	event_id text NOT NULL,
	token text NOT NULL,
	allow_upload integer DEFAULT true NOT NULL,
	allow_download integer DEFAULT true NOT NULL,
	expires_at text,
	revoked_at text,
	created_at text NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (event_id) REFERENCES photo_events(id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_assets (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	sha256 text NOT NULL,
	size integer NOT NULL,
	kind text NOT NULL,
	ext text NOT NULL,
	original_name text NOT NULL,
	path text NOT NULL,
	status text DEFAULT 'pending' NOT NULL,
	source text NOT NULL,
	folder text,
	taken_at text NOT NULL,
	taken_source text NOT NULL,
	width integer,
	height integer,
	duration_ms integer,
	camera text,
	lat real,
	lon real,
	place_id text,
	place_by_user integer DEFAULT false NOT NULL,
	event_id text,
	event_by_user integer DEFAULT false NOT NULL,
	favorite integer DEFAULT false NOT NULL,
	tint text,
	colors text DEFAULT '[]' NOT NULL,
	labels text DEFAULT '[]' NOT NULL,
	content_id text,
	live_video_id text,
	hidden_by_live integer DEFAULT false NOT NULL,
	has_live integer DEFAULT false NOT NULL,
	guest_name text,
	share_id text,
	created_at text NOT NULL,
	deleted_at text,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (place_id) REFERENCES photo_places(id) ON UPDATE no action ON DELETE set null,
	FOREIGN KEY (event_id) REFERENCES photo_events(id) ON UPDATE no action ON DELETE set null,
	FOREIGN KEY (share_id) REFERENCES photo_shares(id) ON UPDATE no action ON DELETE set null
);
CREATE TABLE IF NOT EXISTS photo_tombstones (
	user_id integer NOT NULL,
	sha256 text NOT NULL,
	deleted_at text NOT NULL,
	PRIMARY KEY(user_id, sha256),
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_people (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	name text,
	cover_face_id text,
	hidden integer DEFAULT false NOT NULL,
	created_at text NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_faces (
	id text PRIMARY KEY NOT NULL,
	asset_id text NOT NULL,
	person_id text,
	assignment text DEFAULT 'none' NOT NULL,
	x real NOT NULL,
	y real NOT NULL,
	w real NOT NULL,
	h real NOT NULL,
	score real NOT NULL,
	quality real NOT NULL,
	FOREIGN KEY (asset_id) REFERENCES photo_assets(id) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (person_id) REFERENCES photo_people(id) ON UPDATE no action ON DELETE set null
);
CREATE TABLE IF NOT EXISTS photo_face_rejections (
	face_id text NOT NULL,
	person_id text NOT NULL,
	PRIMARY KEY(face_id, person_id),
	FOREIGN KEY (face_id) REFERENCES photo_faces(id) ON UPDATE no action ON DELETE cascade,
	FOREIGN KEY (person_id) REFERENCES photo_people(id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_jobs (
	id text PRIMARY KEY NOT NULL,
	asset_id text NOT NULL,
	type text NOT NULL,
	status text DEFAULT 'queued' NOT NULL,
	priority integer DEFAULT 0 NOT NULL,
	attempts integer DEFAULT 0 NOT NULL,
	error text,
	locked_until text,
	created_at text NOT NULL,
	FOREIGN KEY (asset_id) REFERENCES photo_assets(id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_devices (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	name text NOT NULL,
	token_hash text NOT NULL,
	created_at text NOT NULL,
	last_seen_at text,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_pairings (
	code_hash text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	expires_at text NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE TABLE IF NOT EXISTS photo_uploads (
	id text PRIMARY KEY NOT NULL,
	user_id integer NOT NULL,
	name text NOT NULL,
	size integer NOT NULL,
	sha256 text,
	modified_at text,
	folder text,
	source text NOT NULL,
	event_id text,
	share_id text,
	guest_name text,
	created_at text NOT NULL,
	FOREIGN KEY (user_id) REFERENCES users(user_id) ON UPDATE no action ON DELETE cascade
);
CREATE UNIQUE INDEX IF NOT EXISTS photo_assets_user_sha ON photo_assets (user_id,sha256);
CREATE INDEX IF NOT EXISTS photo_assets_timeline ON photo_assets (user_id,deleted_at,taken_at,id);
CREATE INDEX IF NOT EXISTS photo_assets_event ON photo_assets (event_id,taken_at);
CREATE INDEX IF NOT EXISTS photo_assets_place ON photo_assets (place_id);
CREATE INDEX IF NOT EXISTS photo_assets_content ON photo_assets (user_id,content_id);
CREATE UNIQUE INDEX IF NOT EXISTS photo_devices_token_hash_unique ON photo_devices (token_hash);
CREATE INDEX IF NOT EXISTS photo_devices_user ON photo_devices (user_id);
CREATE INDEX IF NOT EXISTS photo_events_user ON photo_events (user_id,status,end_at);
CREATE INDEX IF NOT EXISTS photo_faces_asset ON photo_faces (asset_id);
CREATE INDEX IF NOT EXISTS photo_faces_person ON photo_faces (person_id);
CREATE UNIQUE INDEX IF NOT EXISTS photo_jobs_asset_type ON photo_jobs (asset_id,type);
CREATE INDEX IF NOT EXISTS photo_jobs_queue ON photo_jobs (status,priority,created_at);
CREATE INDEX IF NOT EXISTS photo_people_user ON photo_people (user_id);
CREATE INDEX IF NOT EXISTS photo_places_user ON photo_places (user_id,name);
CREATE UNIQUE INDEX IF NOT EXISTS photo_shares_token_unique ON photo_shares (token);
CREATE INDEX IF NOT EXISTS photo_shares_event ON photo_shares (event_id);
CREATE INDEX IF NOT EXISTS photo_uploads_created ON photo_uploads (created_at);
