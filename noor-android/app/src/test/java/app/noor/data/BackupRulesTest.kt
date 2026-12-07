package app.noor.data

import app.noor.data.prayer.PrayerLogRepository
import app.noor.widget.TasbihStore
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The phone's own Google backup is what keeps a streak across a reinstall or a new phone. The rules
 * name the files by hand, so this holds them to the names the code really uses, and keeps the
 * settings file (which holds the rounded location) out of the cloud.
 */
class BackupRulesTest {
    /** The (domain, path) of every include in [file], or only those inside its [section]. */
    private fun includes(file: String, section: String? = null): List<Pair<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/xml/$file"))
        val root = if (section == null) doc.documentElement else doc.getElementsByTagName(section).item(0) as Element
        val nodes = root.getElementsByTagName("include")
        return (0 until nodes.length).map { nodes.item(it) as Element }.map { it.getAttribute("domain") to it.getAttribute("path") }
    }

    private val cloud = includes("data_extraction_rules.xml", "cloud-backup")
    private val transfer = includes("data_extraction_rules.xml", "device-transfer")
    private val legacy = includes("backup_rules.xml")

    private val log = "file" to "datastore/${PrayerLogRepository.STORE}.preferences_pb"
    private val fasts = "file" to "datastore/${app.noor.data.prayer.FastLogRepository.STORE}.preferences_pb"
    private val tasbih = "sharedpref" to "${TasbihStore.FILE}.xml"

    @Test fun theTrackerAndTheCounter_areInEveryBackup() {
        for (rules in listOf(cloud, legacy)) {
            assertTrue("prayer log in $rules", log in rules)
            assertTrue("fast log in $rules", fasts in rules)
            assertTrue("tasbih in $rules", tasbih in rules)
        }
        assertTrue("prayer log in $transfer", log in transfer || ("file" to "datastore/") in transfer)
        assertTrue("tasbih in $transfer", tasbih in transfer)
    }

    @Test fun theSettingsFileWithTheLocation_staysOutOfTheCloud() {
        for (rules in listOf(cloud, legacy)) {
            for ((domain, path) in rules) {
                assertTrue("$domain is not a whole-app domain", domain in setOf("database", "file", "sharedpref"))
                // Only single, named files: never a folder that would bring the settings along.
                assertTrue("$domain:$path names one file", path.isNotEmpty() && path != "." && !path.endsWith("/"))
                assertTrue("$domain:$path is not the settings", "noor_settings" !in path)
            }
        }
    }
}
