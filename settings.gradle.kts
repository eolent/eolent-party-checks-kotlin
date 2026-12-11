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

// Until eolent-parties-kotlin is released, its contracts and its module come from a checkout of that repository at the
// commit in parties-ref.txt (-Peolent.parties.build=<folder>); CI checks it out. After its release the property is dropped.
providers.gradleProperty("eolent.parties.build").orNull?.let {
    includeBuild(it) { name = "eolent-parties-kotlin" }
}

rootProject.name = "eolent-party-checks-kotlin"

include(":party-checks:eolent-party-checks-domain")
include(":party-checks:eolent-party-checks-contracts")
include(":party-checks:eolent-party-checks-application")
include(":party-checks:eolent-party-checks-infrastructure")
include(":party-checks:eolent-party-checks-api")
include(":party-checks:eolent-party-checks")
