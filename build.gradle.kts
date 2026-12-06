plugins {
    // Plugin versions come from gradle/libs.versions.toml. They are declared
    // here with `apply false` so every module uses the same one, and each
    // module then applies the plugin it needs without repeating a version.
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
}
