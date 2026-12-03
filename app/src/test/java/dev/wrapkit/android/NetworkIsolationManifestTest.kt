package dev.wrapkit.android

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.security.NetworkIsolationPolicy
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Automated build gate verifying the Network Isolation Policy on both source and merged manifests.
 */
class NetworkIsolationManifestTest {

    @Test
    fun `source manifest explicitly removes forbidden permissions and disables backups`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        assertThat(manifestFile.exists()).isTrue()

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
        val appNodes = doc.getElementsByTagName("application")
        assertThat(appNodes.length).isEqualTo(1)
        val allowBackup = appNodes.item(0).attributes.getNamedItem("android:allowBackup")?.nodeValue
        assertThat(allowBackup).isEqualTo("false")

        val permNodes = doc.getElementsByTagName("uses-permission")
        for (i in 0 until permNodes.length) {
            val attrs = permNodes.item(i).attributes
            val name = attrs.getNamedItem("android:name")?.nodeValue ?: continue
            val toolsNode = attrs.getNamedItem("tools:node")?.nodeValue
            if (name in NetworkIsolationPolicy.FORBIDDEN_PERMISSIONS) {
                assertThat(toolsNode).isEqualTo("remove")
            }
        }
    }

    @Test
    fun `merged manifests contain zero network or legacy storage permissions`() {
        val mergedDirs = listOf(
            File("build/intermediates/merged_manifests/debug/processDebugMainManifest/AndroidManifest.xml"),
            File("build/intermediates/merged_manifests/release/processReleaseMainManifest/AndroidManifest.xml"),
        ).filter { it.exists() }

        mergedDirs.forEach { manifestFile ->
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
            val permNodes = doc.getElementsByTagName("uses-permission")
            for (i in 0 until permNodes.length) {
                val name = permNodes.item(i).attributes.getNamedItem("android:name")?.nodeValue
                assertThat(name).isNotIn(NetworkIsolationPolicy.FORBIDDEN_PERMISSIONS)
            }
        }
    }

    @Test
    fun `manifest configures typed mediaProcessing foreground service for WorkManager`() {
        val manifestFile = File("src/main/AndroidManifest.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)

        val perms = buildList {
            val permNodes = doc.getElementsByTagName("uses-permission")
            for (i in 0 until permNodes.length) {
                permNodes.item(i).attributes.getNamedItem("android:name")?.nodeValue?.let(::add)
            }
        }
        assertThat(perms).contains("android.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING")

        val services = doc.getElementsByTagName("service")
        val fgsTypes = buildList {
            for (i in 0 until services.length) {
                val attrs = services.item(i).attributes
                val name = attrs.getNamedItem("android:name")?.nodeValue
                if (name == "androidx.work.impl.foreground.SystemForegroundService") {
                    attrs.getNamedItem("android:foregroundServiceType")?.nodeValue?.split('|')?.let(::addAll)
                }
            }
        }
        assertThat(fgsTypes).containsAtLeast("mediaProcessing", "shortService")
    }
}
