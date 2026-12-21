import { dirname, join } from "path";
import { DB_PATH } from "../db/paths";
import { notes } from "../context";

const backupDir = process.env.NOTES_BACKUP_DIR || process.argv[2] || join(dirname(DB_PATH), "backups");

await notes.exports.writeNightly(backupDir);
console.log(`Notes export written to ${join(backupDir, "notes-export")}`);
process.exit(0);
