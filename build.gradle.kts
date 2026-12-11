// Root build configuration for morphe-patches

// quackjs is requested under the GitHub Packages coordinate the Morphe plugin configures,
// which needs read:packages. It is also public on JitPack, so resolve it from there and the
// build no longer depends on package credentials. JitPack is registered for all projects.
allprojects {
    repositories {
        mavenCentral()
        google()
        maven("https://jitpack.io")
    }

    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            substitute(module("app.morphe:quackjs-java"))
                .using(module("com.github.MorpheApp:quackjs-java:0.1.4"))
        }
    }
}
