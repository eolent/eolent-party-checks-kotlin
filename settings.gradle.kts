pluginManagement { includeBuild("build-logic") }

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
        // The nightly build against the kernel's main: the kernel built from a checkout, published to a folder
        // (-Peolent.repository=<folder>); only a project that names the folder looks there.
        providers.gradleProperty("eolent.repository").orNull?.let { maven { url = uri(it) } }
    }
}

rootProject.name = "eolent-party-checks-kotlin"

include(":party-checks:eolent-party-checks-domain")
include(":party-checks:eolent-party-checks-contracts")
include(":party-checks:eolent-party-checks-application")
include(":party-checks:eolent-party-checks-infrastructure")
include(":party-checks:eolent-party-checks-api")
include(":party-checks:eolent-party-checks")
