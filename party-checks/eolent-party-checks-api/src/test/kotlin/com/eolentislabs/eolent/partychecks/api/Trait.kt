package com.eolentislabs.eolent.partychecks.api

/** Names the requirement of the hub's PRD a test proves; read by the hub's `scripts/requirements-check.mjs`. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@Repeatable
annotation class Trait(
    val name: String,
    val value: String,
)
