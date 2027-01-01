package nl.sbase.app

import android.net.Uri
import nl.sbase.core.app.Core

internal fun sendToPhotos(core: Core, uris: List<Uri>, navigate: (String) -> Unit) {
    navigate("/photos")
}
