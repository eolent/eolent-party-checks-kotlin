# Changelog

All notable changes to this repository. The format follows [Keep a Changelog](https://keepachangelog.com); versions follow [SemVer](https://semver.org).

## [Unreleased]

## 0.2.0-alpha.8

The first release of Party checks for Kotlin, on the shared version line with eolent-kotlin, eolent-dotnet and eolent-react `0.2.0-alpha.8` (hub ADR 0024). Built on the released kernel `0.2.0-alpha.8`.

- The Kotlin implementation of the Party checks add-on module (hub `docs/prd/party-checks.md`): a check of the VAT and registration numbers of a company with VIES and ARES when Parties creates or changes it (never in the way of the change), the retry and the optional re-check as per-tenant jobs, the newest result per register, *Check now*, the list, and the event `party-checks.check.invalidated`. PostgreSQL and MySQL.
- API: the same contract as the .NET module (`partyChecksList`, `partyChecksCompaniesGet`, `partyChecksCompaniesCheck`).
- No register is called until a tenant names one in `PartyChecks.Providers`; the answers the tests use are written by hand from the documented shape (`recorded/README.md`).
- The repository skeleton: the five layer projects and the module's artifact, the layer rules as tests, the build and release checks.

**Upgrade:** there is no earlier release on Maven Central, so there is nothing to upgrade from.
- **An application that installs the module** adds `com.eolentislabs.eolent:eolent-party-checks:0.2.0-alpha.8`. It needs the `0.2.0-alpha.8` kernel and `eolent-parties` `0.2.0-alpha.8` (the company lookup).
- **Building this repository:** the version is `0.2.0-alpha.8` (one version for all of Eolent, hub ADR 0024); the build uses the `0.2.0-alpha.8` kernel and, until Parties is on Maven Central, the Parties checkout of `parties-ref.txt`.
