# eolent-party-checks-kotlin

The **Party checks** add-on module of [Eolent](https://github.com/eolent/eolent) for Kotlin and Spring Boot, on PostgreSQL and MySQL: it asks the official registers (the EU's VIES for VAT numbers, the Czech ARES for registration numbers) about the numbers a company of the Parties module carries, keeps what they answered, and says when something that was valid no longer is. It never stands in the way of working with a company.

It implements the hub's specification (PRD `docs/prd/party-checks.md`, ERD `docs/erd/party-checks.md`, [ADR 0013](https://github.com/eolent/eolent/blob/main/docs/adr/0013-add-on-modules.md)), next to [eolent-party-checks-dotnet](https://github.com/eolent/eolent-party-checks-dotnet) and [eolent-party-checks-react](https://github.com/eolent/eolent-party-checks-react). It is an extension module of [eolent-parties-kotlin](https://github.com/eolent/eolent-parties-kotlin).

It builds on the released artifacts of [eolent-kotlin](https://github.com/eolent/eolent-kotlin) (Maven Central, group `com.eolentislabs.eolent`); the kernel is not here. Of Parties it uses `eolent-parties-contracts` (the company lookup) and, in the tests, `eolent-parties`: not released yet, so the build takes them from a checkout of eolent-parties-kotlin at the commit in `parties-ref.txt`.

**No register is called until a tenant names one** in the setting `PartyChecks.Providers` (`vies,ares`). It is empty by default because the usage terms of VIES and ARES have not been read yet: read them before you switch a register on.

## Use

Add `com.eolentislabs.eolent:eolent-party-checks` to a Spring Boot application of Eolent that has the Parties module, its data layer (PostgreSQL or MySQL) and the tenants and identity modules. It brings the jobs and settings modules, which run the two jobs and hold the settings.

| | |
|---|---|
| Operations | `GET /api/v1/party-checks` (`filter[result]`, `filter[provider]`, `filter[companyId]`, newest first); `GET /api/v1/companies/{companyId}/party-checks` (the newest result per register and the registers a check now would ask); `POST /api/v1/companies/{companyId}/party-checks` (*Check now*, idempotent) |
| Permissions | `PartyChecks.Checks.Read`, `PartyChecks.Checks.Run`, `PartyChecks.Jobs.Run` |
| Events | publishes `party-checks.check.invalidated` (a number that was valid is now invalid; no name, no address); handles `parties.company.created`, `.updated` and `.erased` |
| Jobs | `PartyChecks.Retry` (hourly: asks again where the newest result is `unavailable`), `PartyChecks.Recheck` (daily: old results, only when switched on), both per tenant |
| Settings | `PartyChecks.Providers`, `PartyChecks.Recheck.Enabled`, `PartyChecks.Recheck.Days` (tenant), `PartyChecks.Vies.BaseAddress`, `PartyChecks.Ares.BaseAddress` (deployment) |
| Properties | `eolent.party-checks.attempt-timeout` (5 s), `.total-timeout` (15 s), `.retry-delay` (500 ms), `.circuit-breaker` (true) |

A check is made while the outbox delivers the Parties event, after the company is saved: a register that is slow or down never holds up or fails a change of a company. What could not be answered is stored as `unavailable` and asked again hourly. The screens are in [eolent-party-checks-react](https://github.com/eolent/eolent-party-checks-react).

## Limits

- The calls to the registers are made by the outbox dispatcher, one company at a time, up to the total timeout each (15 s by default). A bulk import of companies therefore delays the delivery of the other subscribers of the same outbox until its checks are done: import with `PartyChecks.Providers` empty, and switch the registers on afterwards (the retry job does not check companies that were never asked).
- *Check now* asks the registers inside the request, so it takes as long as they do, at most the total timeout of each register.
- A run of the retry or the re-check makes at most 200 checks (`eolent.party-checks.batch-size`) and stops when its attempt is over; the next run goes on. A company that is skipped (deactivated, erased, its number gone) makes no check, so the run goes past it.
- Deleting the checks of an erased company is done when its erased event is delivered; until then (normally seconds) the rows keep what the registers answered.

## Status

Alpha, in development. Nothing is released or published yet, and a release waits for the release of eolent-parties-kotlin (`docs/releasing.md`).

## Build

JDK 25 and Docker (the database tests start PostgreSQL and MySQL with Testcontainers). While eolent-parties-kotlin is not released, check it out at the commit in `parties-ref.txt` next to this repository and name it:

```bash
./gradlew build -Peolent.parties.build=../eolent-parties-kotlin     # compile (warnings are errors), ktlint, detekt, tests on PostgreSQL 18
./gradlew test -Peolent.db=mysql:9.7 -Peolent.parties.build=../eolent-parties-kotlin
./gradlew checkLicense -Peolent.parties.build=../eolent-parties-kotlin
```

Licence: Apache-2.0.
