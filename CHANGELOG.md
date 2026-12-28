# Changelog

All notable changes to this repository. The format follows [Keep a Changelog](https://keepachangelog.com); versions follow [SemVer](https://semver.org).

## [Unreleased]

## [0.2.0-alpha.19] - 2026-12-28

**Upgrade from `0.2.0-alpha.18`:** raise `eolent-party-checks` to `0.2.0-alpha.19` together with the kernel and `eolent-parties` (both `0.2.0-alpha.19`). The module has no schema change in this release.

- Raised to the kernel's `0.2.0-alpha.19` and to Parties `0.2.0-alpha.19` (`eolent-kernel`, `eolent-parties` in `gradle/libs.versions.toml`), one version for all of Eolent (hub ADR 0024).
- `hub-ref.txt` moved to the hub commit of the kernel's `0.2.0-alpha.19`; `dotnet-ref.txt` is unchanged.

## 0.2.0-alpha.18

**Upgrade from `0.2.0-alpha.17`:** raise `eolent-party-checks` to `0.2.0-alpha.18` together with the kernel and `eolent-parties` (both `0.2.0-alpha.18`). The module has no schema change in this release.

- Raised to the kernel's `0.2.0-alpha.18` and to Parties `0.2.0-alpha.18` (`eolent-kernel`, `eolent-parties` in `gradle/libs.versions.toml`), one version for all of Eolent (hub ADR 0024).
- The messages of the module in German, Spanish, French, Italian, Brazilian Portuguese, Polish, Dutch, Slovak, Japanese and Simplified Chinese (ten new files, machine drafts that are unreviewed); the `languages` job of CI expects all twelve languages.
- CI only, no change to the packages: a `registry` job checks the module's manifest against the hub's API path registry (step R4 of the API path registry plan).
- `hub-ref.txt` moved to the hub commit of the kernel's `0.2.0-alpha.18`; `dotnet-ref.txt` is unchanged.

## 0.2.0-alpha.17

On the shared version line with eolent-kotlin, eolent-parties-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.17` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.17`. The module is unchanged: no change in its code, API or manifest beyond the version. (No `0.2.0-alpha.16` of this module was published.)

- Kernel `0.2.0-alpha.17` (Maven Central) and Parties `0.2.0-alpha.17`. The kernel's alpha.17 moved its people lookup to `GET /api/v1/user-lookup`; this module does not use it.
- `dotnet-ref.txt` is unchanged (the current commit of eolent-party-checks-dotnet, which has not been released); `hub-ref.txt` is the hub commit of the kernel's `0.2.0-alpha.17`.

**Upgrade:** change the version of `eolent-party-checks` to `0.2.0-alpha.17` (the one version for all of Eolent, hub ADR 0024); it needs the `0.2.0-alpha.17` kernel and `eolent-parties` `0.2.0-alpha.17`.

## 0.2.0-alpha.15

On the shared version line with eolent-kotlin, eolent-parties-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.15` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.15`. The module is unchanged: no change in its code, API or manifest beyond the version.

- Kernel `0.2.0-alpha.15` and Parties `0.2.0-alpha.15` (Maven Central).
- `dotnet-ref.txt` is unchanged (the current commit of eolent-party-checks-dotnet, which has not been released); `hub-ref.txt` is the hub commit of the kernel's `0.2.0-alpha.15`.

**Upgrade:** change the version of `eolent-party-checks` to `0.2.0-alpha.15` (the one version for all of Eolent, hub ADR 0024); it needs the `0.2.0-alpha.15` kernel and `eolent-parties` `0.2.0-alpha.15`.

## 0.2.0-alpha.14

On the shared version line with eolent-kotlin, eolent-parties-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.14` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.14`. The module is unchanged: no change in its code, API or manifest beyond the version.

- Kernel `0.2.0-alpha.14` and Parties `0.2.0-alpha.14` (Maven Central).
- `dotnet-ref.txt` is the current commit of eolent-party-checks-dotnet (which has not been released; its module and OpenAPI description are unchanged, so the copies in the tests are too); `hub-ref.txt` is the hub commit of the kernel's `0.2.0-alpha.14`.

**Upgrade:** change the version of `eolent-party-checks` to `0.2.0-alpha.14` (the one version for all of Eolent, hub ADR 0024); it needs the `0.2.0-alpha.14` kernel and `eolent-parties` `0.2.0-alpha.14`.

## 0.2.0-alpha.13

The first release of Party checks for Kotlin on Maven Central. `0.2.0-alpha.9` was never published (its build needed a checkout of Parties, which was not released); this version replaces it, on the shared version line with eolent-kotlin, eolent-parties-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.13` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.13`.

- Built on the released Parties `0.2.0-alpha.13` (`eolent-parties-contracts`, and `eolent-parties` in the tests) from Maven Central: the checkout of eolent-parties-kotlin, `parties-ref.txt` and the `-Peolent.parties.build` option are gone, so the published POMs depend on published artifacts only.
- Moved to the kernel `0.2.0-alpha.13`; the `hub-ref.txt` and `dotnet-ref.txt` commits and the copies of the .NET module's manifest and OpenAPI description follow (the contract is unchanged).
- A failed call of a register is still `unavailable` with the reason `timeout`, `http <status>` or `no answer`: the kernel's client throws `OutgoingCallException` since `0.2.0-alpha.12`, and the reason is read from the whole chain of causes.

**Upgrade:** there is no earlier release on Maven Central.
- **An application that installs the module** adds `com.eolentislabs.eolent:eolent-party-checks:0.2.0-alpha.13`. It needs the `0.2.0-alpha.13` kernel and `eolent-parties` `0.2.0-alpha.13`.
- **Building this repository:** the version is `0.2.0-alpha.13`; `./gradlew build` needs no checkout of Parties any more.

## 0.2.0-alpha.9

The first release of Party checks for Kotlin, on the shared version line with eolent-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.9` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.9`.

- The Kotlin implementation of the Party checks add-on module (hub `docs/prd/party-checks.md`): a check of the VAT and registration numbers of a company with VIES and ARES when Parties creates or changes it (never in the way of the change), the retry and the optional re-check as per-tenant jobs, the newest result per register, *Check now*, the list, and the event `party-checks.check.invalidated`. PostgreSQL and MySQL.
- API: the same contract as the .NET module (`partyChecksList`, `partyChecksCompaniesGet`, `partyChecksCompaniesCheck`).
- No register is called until a tenant names one in `PartyChecks.Providers`; the answers the tests use are written by hand from the documented shape (`recorded/README.md`).
- The repository skeleton: the five layer projects and the module's artifact, the layer rules as tests, the build and release checks.

**Upgrade:** there is no earlier release on Maven Central, so there is nothing to upgrade from.
- **An application that installs the module** adds `com.eolentislabs.eolent:eolent-party-checks:0.2.0-alpha.9`. It needs the `0.2.0-alpha.9` kernel and `eolent-parties` `0.2.0-alpha.9` (the company lookup).
- **Building this repository:** the version is `0.2.0-alpha.9` (one version for all of Eolent, hub ADR 0024); the build uses the `0.2.0-alpha.9` kernel.
