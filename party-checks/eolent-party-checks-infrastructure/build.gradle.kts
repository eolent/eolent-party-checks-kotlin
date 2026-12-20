plugins { id("eolent.kotlin-library") }

description = "Eolent Party checks module, infrastructure: the table (PostgreSQL and MySQL), the store and the clients of VIES and ARES."

dependencies {
    api(project(":party-checks:eolent-party-checks-application"))
    api(libs.eolent.kernel.data)
    api(libs.eolent.kernel.http)
    implementation("org.slf4j:slf4j-api")
}
