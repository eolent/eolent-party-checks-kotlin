plugins { id("eolent.kotlin-library") }

description = "Eolent Party checks module, application layer: checking, the retry and re-check, and the store and register ports."

dependencies {
    api(project(":party-checks:eolent-party-checks-domain"))
    api(project(":party-checks:eolent-party-checks-contracts"))
    api(libs.eolent.kernel)
    // What other modules may ask Parties: the company by id (the lookup).
    api(libs.eolent.parties.contracts)
}
