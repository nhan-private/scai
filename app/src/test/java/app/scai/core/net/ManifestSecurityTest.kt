package app.scai.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Phase 17 (P16-K5): private app data is excluded from cloud backup and Android 12+ device-to-device transfer. */
class ManifestSecurityTest {
    private fun main(path: String) = listOf(File("src/main/$path"), File("app/src/main/$path")).first { it.exists() }.readText()

    @Test fun backupAndDeviceTransferAreExcluded() {
        val manifest = main("AndroidManifest.xml")
        assertTrue(manifest.contains("android:allowBackup=\"false\""))
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        val rules = main("res/xml/data_extraction_rules.xml").replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        for (section in listOf("cloud-backup", "device-transfer")) {
            val body = Regex("<$section>(.*?)</$section>", RegexOption.DOT_MATCHES_ALL).find(rules)!!.groupValues[1]
            for (d in listOf("root", "file", "database", "sharedpref", "external"))
                assertTrue("$section excludes $d", body.contains("<exclude domain=\"$d\" path=\".\" />"))
            assertEquals("$section includes nothing", -1, body.indexOf("<include"))
        }
    }

    @Test fun onlyTheLauncherActivityIsExported() {
        val manifest = main("AndroidManifest.xml")
        assertEquals("exported=true count", 1, Regex("android:exported=\"true\"").findAll(manifest).count())
    }
}
