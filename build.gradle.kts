plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.maven.publish) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kmp.library) apply false
}

// ==================== Project coordinates ====================
allprojects {
    group = "cn.enaium.jpeg"
    // <this library's version>-fixed.<pinned libjpeg-turbo release>: the
    // binding is versioned on its own, and the suffix records the exact
    // upstream release it wraps.
    version = "1.0.0-fixed.3.2.2"
}
