package com.pj.ledger.data.repository

import com.pj.ledger.data.local.dao.EmploymentDao
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.aucklandToday
import java.time.LocalDate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class EmploymentRecords(
    val jobs: List<Employment>,
    val settings: PayrollSettings?,
    val grants: List<LeaveGrant>,
    val cadences: List<LeaveCadence>
)

class EmploymentRepository(private val dao: EmploymentDao) {
    val records = combine(dao.history().map { rows -> rows.map { it.withRoleFields() } }, dao.settings(), dao.grants(), dao.cadences(), ::EmploymentRecords)

    suspend fun save(job: Employment, previousId: String?) = dao.save(job, previousId)
    suspend fun save(settings: PayrollSettings) = dao.save(settings)
    suspend fun save(cadence: LeaveCadence) = dao.save(cadence)
    suspend fun save(grant: LeaveGrant, roleId: String? = null) {
        val today = aucklandToday()
        require(LocalDate.parse(grant.earned) <= today && grant.paidDate?.let { LocalDate.parse(it) <= today } != false) {
            "Earned and paid dates cannot be in the future."
        }
        if (roleId == null) dao.save(grant) else dao.saveForRole(grant, roleId)
    }

    suspend fun delete(job: Employment) = dao.removeRole(job.id)
    suspend fun delete(grant: LeaveGrant) = dao.removeGrant(grant.id)
    suspend fun delete(cadence: LeaveCadence) = dao.removeCadence(cadence.id)
}
