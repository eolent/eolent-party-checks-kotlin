package com.eolentislabs.eolent.partychecks.application

/** The registers a tenant uses, comma-separated; empty (the default) switches every call off. */
public const val PROVIDERS_SETTING: String = "PartyChecks.Providers"

/** Whether old results are checked again. */
public const val RECHECK_ENABLED_SETTING: String = "PartyChecks.Recheck.Enabled"

/** After how many days a result is old. */
public const val RECHECK_DAYS_SETTING: String = "PartyChecks.Recheck.Days"

/** The base address of VIES, a setting of the deployment. */
public const val VIES_ADDRESS_SETTING: String = "PartyChecks.Vies.BaseAddress"

/** The base address of ARES, a setting of the deployment. */
public const val ARES_ADDRESS_SETTING: String = "PartyChecks.Ares.BaseAddress"
