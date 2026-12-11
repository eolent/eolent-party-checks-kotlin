plugins { id("eolent.kotlin-library") }

description =
    "Eolent Party checks module: asks VIES and ARES about the numbers of the companies of Parties. The artifact an application installs."

dependencies {
    api(project(":party-checks:eolent-party-checks-api"))
    // What runs the retry and re-check jobs and stores the module's settings.
    api(libs.eolent.jobs)
    api(libs.eolent.settings)
}
