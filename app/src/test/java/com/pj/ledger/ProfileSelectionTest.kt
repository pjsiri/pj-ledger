package com.pj.ledger

import com.pj.ledger.data.backup.*
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.data.repository.EmploymentRecords
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ProfileSelectionTest {
    private val empty = Archive.empty()
    private val data = """{
        "schemaVersion":1,"currency":"NZD","moneyUnit":"NZD dollars, including cents",
        "employment":[{"name":"Now","from":"2026-01","to":null,"annualBaseNZD":56000},
            {"name":"Before","from":"2023-02","to":"2024-07","annualBaseNZD":28000,"review":"Check salary"}],
        "payroll":{"employeeKiwiSaverPercent":3.5},
        "budgetFromSavedPlan":[{"id":"a","name":"Water","amount":20,"freq":"Monthly","cat":"Utilities","enabled":true}],
        "budgetFromEarlierRecordsToReview":[{"id":"b","name":"Coffee","amount":2,"freq":"Weekly","cat":"Food"}],
        "assets":{"accounts":[{"id":"cash","name":"Demo","category":"Cash","amount":null}]},
        "goalsToReview":[{"name":"Buffer","target":200,"linkedAssetId":"cash","contribution":null}]
    }""".encodeToByteArray()

    @Test fun normalizedProfileIncludesPayrollHistoryAndCurrentBills() {
        val preview = Profile.read(Profile.normalize(data), empty)
        val accepted = preview.recommended.associate { it.token to it.fields.toSet() }
        val result = preview.merge(empty, accepted)
        assertEquals("a", result.expenses.single().id)
        assertTrue(result.goals.isEmpty())
        assertEquals(2, preview.manual.size)
        assertTrue(result.jobs.single { it.end != null }.estimated)
        val jobs = EmploymentRecords(result.jobs, result.payroll.single(), emptyList(), emptyList())
        assertNotNull(IncomeState(jobs, emptyList(), LocalDate.of(2026, 6, 1)).net)
        val copy = Profile.read(preview.reviewedBytes(empty, accepted), empty)
        assertEquals(result, copy.merge(empty, copy.newRows.associate { it.token to it.fields.toSet() }))
        val again = Profile.read(data, result)
        assertTrue(again.recommended.isEmpty())
        assertEquals(accepted.size, again.identical)
    }
}
