package ai.anylegal.prose.runtime

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Assets and digests for the F-Droid flavor.
 *
 * The FOSS APK carries no proot binary. The user taps one button and the app
 * downloads the CI-built arm64 proot bundle and the Ubuntu rootfs from the
 * release page, verifies each file against the SHA-256 below, and only then
 * unpacks it into app storage.
 *
 * Both digests are of the published release assets. When the `assets` job of
 * .github/workflows/android.yml rebuilds them, update these two values in the
 * same change. A mismatch is shown in the Shell tab and nothing is extracted.
 */
object ProotAssets {

    const val RELEASE_BASE =
        "https://github.com/justfukkinoff-oss/anylegal-oss/releases/latest/download"

    const val PROOT_ASSET = "anylegal-proot-arm64.tar.gz"
    const val PROOT_SHA256 = "c29d4f39449e70042ba2ad1ff1ea6c2acf08bd58070427d16f2e171998d89193"
    const val PROOT_SIZE_BYTES = 153_000L

    const val ROOTFS_ASSET = "anylegal-rootfs-arm64.tar.gz"
    const val ROOTFS_SHA256 = "a6d08aa6fe12f73251109820537331c23297548f1c045fee616975fd06c35e63"
    const val ROOTFS_SIZE_BYTES = 154_071_062L

    val prootUrl: String get() = "$RELEASE_BASE/$PROOT_ASSET"
    val rootfsUrl: String get() = "$RELEASE_BASE/$ROOTFS_ASSET"

    fun megabytes(bytes: Long): String = "${(bytes + 5 * 1024 * 1024) / (1024 * 1024)} MB"
}

/**
 * Downloads and verifies the proot bundle for the FOSS flavor.
 *
 * The bundle contains proot, its loader, libtalloc.so.2 and
 * libandroid-shmem.so, which are the file names proot's dynamic section asks
 * for. Nothing is unpacked until the SHA-256 matches.
 */
class ProotBundleInstaller(
    private val context: Context,
    private val installer: RootfsInstaller,
) {

    val bundleDir: File get() = File(context.filesDir, "proot")

    fun isProotReady(): Boolean = File(bundleDir, "proot").isFile

    suspend fun installProot(onProgress: (InstallProgress) -> Unit) = withContext(Dispatchers.IO) {
        val cache = File(context.cacheDir, "proot-download").apply { mkdirs() }
        val archive = File(cache, "proot.tar.gz")
        val staging = File(cache, "proot-staging")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            installer.fetch(
                url = ProotAssets.prootUrl,
                expectedSha256 = ProotAssets.PROOT_SHA256,
                target = archive,
                onProgress = onProgress,
            )
            onProgress(InstallProgress("extracting", "unpacking the proot bundle"))
            installer.extractTar(archive, staging) { }
            val proot = File(staging, "proot")
            require(proot.isFile) { "The proot bundle did not contain a proot binary" }
            proot.setExecutable(true, false)
            File(staging, "loader").takeIf { it.isFile }?.setExecutable(true, false)

            bundleDir.deleteRecursively()
            if (!staging.renameTo(bundleDir)) {
                staging.copyRecursively(bundleDir, overwrite = true)
                staging.deleteRecursively()
            }
            File(bundleDir, "proot").setExecutable(true, false)
            onProgress(InstallProgress("installed", "proot bundle ready", 100))
        } finally {
            archive.delete()
            staging.deleteRecursively()
        }
    }

    fun uninstall() {
        bundleDir.deleteRecursively()
    }
}
