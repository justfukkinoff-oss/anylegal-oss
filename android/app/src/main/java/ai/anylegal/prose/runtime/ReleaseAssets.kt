package ai.anylegal.prose.runtime

/**
 * The one release asset the app downloads: the Ubuntu arm64 rootfs.
 *
 * proot itself is not an asset. Android 10 and later refuse execve() on a file
 * in app storage, so proot must be a packaged native library
 * (jniLibs/arm64-v8a/libproot_exec.so) in every flavor. Only the rootfs is
 * fetched, and only when the user taps the button.
 *
 * The digest below must equal the SHA-256 of the published asset byte for byte.
 * The rootfs CI job runs only when scripts/build-rootfs.sh changes, so the
 * bytes stay stable. If that asset is rebuilt, update this value in the same
 * change.
 */
object ReleaseAssets {

    const val RELEASE_BASE = "https://github.com/justfukkinoff-oss/anylegal-oss/releases/latest/download"

    const val ROOTFS_ASSET = "anylegal-rootfs-arm64.tar.gz"
    const val ROOTFS_SHA256 = "a6d08aa6fe12f73251109820537331c23297548f1c045fee616975fd06c35e63"
    const val ROOTFS_SIZE_BYTES = 154_071_062L

    val rootfsUrl: String get() = "$RELEASE_BASE/$ROOTFS_ASSET"

    fun megabytes(bytes: Long): String = "${bytes / 1_048_576} MB"
}
