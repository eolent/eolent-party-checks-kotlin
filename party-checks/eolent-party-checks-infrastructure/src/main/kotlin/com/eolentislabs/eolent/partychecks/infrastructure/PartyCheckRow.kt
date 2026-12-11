package com.eolentislabs.eolent.partychecks.infrastructure

import com.eolentislabs.eolent.data.TenantScopedEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

// The row of the module's table. Tenant-scoped (Hibernate adds the tenant to every statement) and open, like every member of
// an entity, so that Hibernate can make lazy proxies. No association: the company is named by its id.
@Entity
@Table(name = "partychecks_check")
internal open class PartyCheckRow(
    @field:Id open var id: UUID = UUID(0, 0),
    @field:Column(name = "company_id", nullable = false) open var companyId: UUID = UUID(0, 0),
    @field:Column(nullable = false, length = 10) open var provider: String = "",
    @field:Column(length = 50) open var number: String? = null,
    @field:Column(name = "checked_at", nullable = false) open var checkedAt: Instant = Instant.EPOCH,
    @field:Column(nullable = false, length = 12) open var result: String = "",
    @field:Column(name = "register_name", length = 500) open var registerName: String? = null,
    @field:Column(name = "register_address", length = 1000) open var registerAddress: String? = null,
    @field:Column(length = 200) open var error: String? = null,
    @field:Column(name = "created_at", nullable = false) open var createdAt: Instant = Instant.EPOCH,
) : TenantScopedEntity()
