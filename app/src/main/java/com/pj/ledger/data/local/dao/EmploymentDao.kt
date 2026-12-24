package com.pj.ledger.data.local.dao

import androidx.room.*
import com.pj.ledger.data.local.entity.*
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

@Dao
abstract class EmploymentDao {
    @Query("SELECT * FROM employment ORDER BY start")
    abstract fun history(): Flow<List<Employment>>

    @Query("SELECT * FROM employment WHERE id = :id")
    protected abstract suspend fun find(id: String): Employment?

    @Query("""SELECT EXISTS(SELECT 1 FROM employment WHERE id != :id
        AND (:finish IS NULL OR start <= :finish) AND (end IS NULL OR end >= :begin))""")
    protected abstract suspend fun overlaps(id: String, begin: String, finish: String?): Boolean

    @Upsert protected abstract suspend fun write(role: Employment)

    @Transaction
    open suspend fun save(role: Employment, previousId: String? = null) {
        if (previousId != null) {
            val old = requireNotNull(find(previousId))
            require(role.id != old.id && role.start > old.start && old.active(role.start)) {
                "Choose a later month within the previous role."
            }
            write(old.copy(end = YearMonth.parse(role.start).minusMonths(1).toString()))
        }
        require(!overlaps(role.id, role.start, role.end)) { "Employment months overlap another record." }
        write(role)
    }

    @Query("DELETE FROM employment WHERE id = :id")
    abstract suspend fun removeRole(id: String)

    @Query("SELECT * FROM payroll_settings WHERE id = 1")
    abstract fun settings(): Flow<PayrollSettings?>
    @Upsert abstract suspend fun save(settings: PayrollSettings)

    @Query("SELECT * FROM leave_grants ORDER BY earned DESC")
    abstract fun grants(): Flow<List<LeaveGrant>>
    @Upsert abstract suspend fun save(grant: LeaveGrant)

    @Transaction
    open suspend fun saveForRole(grant: LeaveGrant, roleId: String) {
        require(find(roleId)?.active(grant.earned.take(7)) == true) {
            "Choose an earned date within this employment period."
        }
        save(grant)
    }
    @Query("DELETE FROM leave_grants WHERE id = :id")
    abstract suspend fun removeGrant(id: String)

    @Query("SELECT * FROM leave_cadences ORDER BY reason")
    abstract fun cadences(): Flow<List<LeaveCadence>>
    @Upsert abstract suspend fun save(cadence: LeaveCadence)
    @Query("DELETE FROM leave_cadences WHERE id = :id")
    abstract suspend fun removeCadence(id: String)
}
