# eolent-party-checks-kotlin

The **Party checks** add-on module of [Eolent](https://github.com/eolent/eolent) for Kotlin and Spring Boot, on PostgreSQL and MySQL: it asks the official registers (the EU's VIES for VAT numbers, the Czech ARES for registration numbers) about the numbers a company of the Parties module carries, keeps what they answered, and says when something that was valid no longer is. It never stands in the way of working with a company.

It implements the hub's specification (PRD `docs/prd/party-checks.md`, ERD `docs/erd/party-checks.md`, [ADR 0013](https://github.com/eolent/eolent/blob/main/docs/adr/0013-add-on-modules.md)), next to [eolent-party-checks-dotnet](https://github.com/eolent/eolent-party-checks-dotnet) and [eolent-party-checks-react](https://github.com/eolent/eolent-party-checks-react). It is an extension module of [eolent-parties-kotlin](https://github.com/eolent/eolent-parties-kotlin).

It builds on the released artifacts of [eolent-kotlin](https://github.com/eolent/eolent-kotlin) (Maven Central, group `com.eolentislabs.eolent`); the kernel is not here.

## Status

Alpha, in development: this is the skeleton, with an empty module. Nothing is released or published yet.

## Build

JDK 25 and Docker (the database tests start PostgreSQL and MySQL with Testcontainers).

```bash
./gradlew build                     # compile (warnings are errors), ktlint, detekt, tests
./gradlew checkLicense
```

Licence: Apache-2.0.
