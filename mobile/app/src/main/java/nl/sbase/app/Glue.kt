package nl.sbase.app

import android.net.Uri
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.text.t
import nl.sbase.core.ui.Notices
import nl.sbase.photos.PhotosFeature

/** Copies the files right away, because the permission to read them ends with the activity, and shows how it goes. */
internal fun sendToPhotos(core: Core, notices: Notices, uris: List<Uri>, navigate: (String) -> Unit) {
    core.scope.launch {
        val unreadable = PhotosFeature.upload(core, uris)
        if (unreadable > 0) notices.error(t("app.photos.unreadable", "count" to unreadable))
    }
    navigate("/photos?upload=1")
}
