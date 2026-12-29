# Setting up Momenten on the server

Run once as the user that runs `sbase.service`, after the deploy.

1. Create the photo folder on the large disk:
   ```bash
   sudo mkdir -p /mnt/storage/sbase-photos && sudo chown "$USER" /mnt/storage/sbase-photos
   ```
2. Add to `.env` in the repository:
   ```bash
   echo "PHOTOS_DIR=/mnt/storage/sbase-photos" >> .env
   echo "PHOTOS_WORKER_TOKEN=$(openssl rand -hex 32)" >> .env
   ```
   `WORKER_HOURS=23-07` limits face recognition and search indexing to the night. Thumbnails are always made at once.
3. Install the full ffmpeg from RPM Fusion; Fedora's own build cannot read iPhone and Pixel video:
   ```bash
   sudo dnf install https://mirrors.rpmfusion.org/free/fedora/rpmfusion-free-release-$(rpm -E %fedora).noarch.rpm
   sudo dnf swap ffmpeg-free ffmpeg --allowerasing
   ```
4. Install and start the worker (downloads about 1.6 GB of models):
   ```bash
   ./photos-worker/install.sh --enable --start
   loginctl enable-linger "$USER"
   systemctl --user restart sbase.service
   ```
5. Give your user the `photos` permission in Pulse or with `bun run db:user grant <username> photos`.

After an update that changes `photos-worker/`, run `./photos-worker/install.sh --start` again.

## Backup

`sbase.db` holds names, events, places and favourites and is part of the daily database backup. The originals in `PHOTOS_DIR`
are not; back them up separately. The cache and the index can be rebuilt.
