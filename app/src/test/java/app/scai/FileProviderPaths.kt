package app.scai

import androidx.core.content.FileProvider

/**
 * FileProvider keeps the folders of the first app it saw for the whole process. Each test starts a new app with new
 * folders, so publishing a file into SCAI's private library fails unless the old folders are forgotten first.
 */
fun forgetFileProviderPaths() {
    runCatching {
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (cache.get(null) as MutableMap<*, *>).clear()
    }
}
