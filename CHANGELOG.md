# Changelog

All notable changes to this repository. The format follows [Keep a Changelog](https://keepachangelog.com); versions follow [SemVer](https://semver.org).

## [Unreleased]

- The Kotlin implementation of the Party checks add-on module (hub `docs/prd/party-checks.md`): a check of the VAT and registration numbers of a company with VIES and ARES when Parties creates or changes it (never in the way of the change), the retry and the optional re-check as per-tenant jobs, the newest result per register, *Check now*, the list, and the event `party-checks.check.invalidated`. PostgreSQL and MySQL. Nothing is released yet.
- API: the same contract as the .NET module (`partyChecksList`, `partyChecksCompaniesGet`, `partyChecksCompaniesCheck`).
- No register is called until a tenant names one in `PartyChecks.Providers`; the answers the tests use are written by hand from the documented shape (`recorded/README.md`).
- The repository skeleton: the five layer projects and the module's artifact, the layer rules as tests, the build and release checks.
