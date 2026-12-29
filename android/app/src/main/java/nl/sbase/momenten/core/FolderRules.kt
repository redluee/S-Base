package nl.sbase.momenten.core

import nl.sbase.momenten.data.FolderEntity

/** A MediaStore bucket as it is on the phone right now. */
data class Bucket(
    val id: Long,
    val name: String,
    val relativePath: String,
    val count: Int,
    val bytes: Long,
    val coverUri: String?,
)

object FolderRules {
    fun isCamera(relativePath: String): Boolean = relativePath.trim('/').equals("DCIM/Camera", ignoreCase = true)

    /**
     * Folders that appeared since the last look. Only the camera is switched on by itself; every other folder
     * stays off and, after the first scan, is flagged so the app can offer it.
     */
    fun discover(buckets: List<Bucket>, known: List<FolderEntity>): List<FolderEntity> {
        val ids = known.mapTo(HashSet()) { it.bucketId }
        val first = known.isEmpty()
        return buckets.filter { it.id !in ids }.map {
            val camera = isCamera(it.relativePath)
            FolderEntity(
                bucketId = it.id,
                name = it.name,
                relativePath = it.relativePath,
                enabled = camera,
                sinceSeconds = 0,
                isNew = !first && !camera,
            )
        }
    }
}
