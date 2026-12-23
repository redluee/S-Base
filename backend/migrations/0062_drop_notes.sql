DROP TABLE IF EXISTS notes_fts;
DROP TABLE IF EXISTS notes_import_sources;
DROP TABLE IF EXISTS notes_files;
DROP TABLE IF EXISTS notes_changes;
DROP TABLE IF EXISTS notes_versions;
DROP TABLE IF EXISTS notes_items;
DELETE FROM usermodulepermissions WHERE module_id IN (SELECT module_id FROM modules WHERE module_name = 'notes');
DELETE FROM modules WHERE module_name = 'notes';
