extension {
    name = "extensions/extension.mpe"
}

android {
    namespace = "app.nopro200.extension"
}

dependencies {
    // Shared extension helpers (Logger, Utils, StringRef, settings base classes) plus the
    // settings UI framework that the settings patch injects into the app.
    implementation(libs.morphe.extensions.library)
    compileOnly(libs.annotation)
}
