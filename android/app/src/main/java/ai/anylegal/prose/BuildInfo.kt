package ai.anylegal.prose

/**
 * Distribution facts the UI shows on the Settings and Shell screens.
 *
 * [nativeAbi] comes from src/main/cpp/abi.c, which is compiled from source for
 * every flavor. It is the only native library the FOSS build contains.
 */
object BuildInfo {

    init {
        System.loadLibrary("anylegal_abi")
    }

    external fun nativeAbi(): String

    val distribution: String get() = BuildConfig.DISTRIBUTION_LABEL

    val bundledProot: Boolean get() = BuildConfig.BUNDLED_PROOT

    /** "0.2.0 (2), arm64-v8a, F-Droid (FOSS)" */
    fun describe(): String =
        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), " +
            runCatching { nativeAbi() }.getOrDefault("native lib missing") +
            ", $distribution"
}
