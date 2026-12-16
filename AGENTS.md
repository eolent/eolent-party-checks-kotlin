# AGENTS.md

Guidance for AI coding agents (and humans) working in this repository.

## What this repository is

The Kotlin and Spring implementation of the **Party checks** add-on module of Eolent (hub [ADR 0013](https://github.com/eolent/eolent/blob/main/docs/adr/0013-add-on-modules.md)), on PostgreSQL and MySQL. The specification lives in the hub, [eolent/eolent](https://github.com/eolent/eolent): the PRD `docs/prd/party-checks.md`, the ERD `docs/erd/party-checks.md`, the API conventions and the ADRs. When this code and the specification disagree, the specification wins, and the fix is a pull request in one of the two repositories, not a silent difference. The .NET implementation, [eolent-party-checks-dotnet](https://github.com/eolent/eolent-party-checks-dotnet), has the same manifest, operations, permissions and OpenAPI contract: `ContractTest` compares them with copies of its files (`party-checks/eolent-party-checks-api/src/test/resources/dotnet`) at the commit in `dotnet-ref.txt`; the `dotnet copies` CI job, not the unit test, holds the copies to that commit.

The kernel is **not** here: this repository uses the released `com.eolentislabs.eolent` artifacts from Maven Central (from [eolent-kotlin](https://github.com/eolent/eolent-kotlin)). Parties is not released yet, so its contracts and its module come from a checkout of [eolent-parties-kotlin](https://github.com/eolent/eolent-parties-kotlin) at the commit in `parties-ref.txt` (`settings.gradle.kts`, `-Peolent.parties.build=<folder>`; CI checks it out). Move `parties-ref.txt` when Parties changes something this module needs; drop all of it once Parties is released. Something the module needs from the kernel is a change in eolent-kotlin first, released, then taken here by raising `eolent-kernel` in `gradle/libs.versions.toml`.

## Layout

```
settings.gradle.kts, build.gradle.kts, gradle.properties   the version of every artifact is gradle.properties' version
gradle/libs.versions.toml     every dependency version, only here (eolent-kernel: the kernel release this builds on)
build-logic/                  the shared Gradle plugins (explicit API, warnings as errors, ktlint, detekt, publication)
party-checks/eolent-party-checks-domain, -contracts, -application, -infrastructure, -api, eolent-party-checks   the module's layers and its artifact
```

Layer rules (checked by `ArchitectureTest`): the domain and the contracts import no framework; the application layer imports no Spring, JPA, JDBC or web type (Jackson trees are allowed there on purpose: the kernel's audit change sets are computed from them); the infrastructure layer does not use the api layer; projects depend only inwards.

## Tests

Each test of a PRD requirement is tagged `@Trait("requirement", "W1")`; CI runs the hub's `scripts/requirements-check.mjs` at the commit in `hub-ref.txt`. The registers' answers are recorded files (`party-checks/eolent-party-checks-api/src/test/resources/recorded`): no test calls VIES or ARES.

## Hosting the tests

The tests host Parties and this module together (`PartyChecksHost`) on a real database; companies are made through the Parties API, the Parties events are delivered with `OutboxDispatcher.dispatchDue()`, and the registers are a fake server on loopback (`FakeRegisters`). The scheduler is off (`eolent.jobs.enabled=false`) and the tests run the jobs themselves on a clock they move; the circuit breaker is off so one test's failing register does not answer the next.

## Versions

- One version for every artifact (`version` in `gradle.properties`), and the `version` of the module manifest equals it (`checkManifestVersions`).
- While the major version is `0`, a version of Party checks supports one kernel minor: `0.2.x` needs a `0.2` kernel.
- **Releases are the maintainers' decision.** Do not create tags, run the release workflow or publish anything.

## Rules

1. Warnings are errors. Do not suppress an analyzer to make the build pass; fix the code.
2. A new dependency must be permissive (hub ADR 0005); add its version to `gradle/libs.versions.toml` only; `./gradlew checkLicense` checks it.
3. Sign off every commit (`git commit -s`); the DCO check rejects unsigned commits.
4. Never commit secrets, credentials, tokens or personal data. Sample data uses invented names and the domains `example.com`, `*.example` and `*.test`.
5. Keep pull requests small and tied to one plan item.
6. This repository is public. A file, test or commit message names no customer, employer, internal project or private repository, and holds no path of a machine.
7. Before you build a new feature, check the hub's [list of planned commercial add-ons](https://github.com/eolent/eolent/blob/main/docs/free-and-commercial.md#planned-commercial-add-ons). A feature on it is not added to the open-source repositories; tell the person you work for instead (hub [ADR 0028](https://github.com/eolent/eolent/blob/main/docs/adr/0028-commercial-features-and-contributions.md)). If you cannot read the list, ask that person before you build the feature.

## Checks before proposing a change

```bash
./gradlew build                          # tests run on PostgreSQL 18 (Docker)
./gradlew test -Peolent.db=mysql:9.7     # the same tests on MySQL
./gradlew checkLicense
```
