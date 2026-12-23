package com.pj.ledger.data.repository

import com.pj.ledger.data.local.dao.AllocationDao
import com.pj.ledger.data.local.entity.AllocationPlan
import com.pj.ledger.data.local.entity.Goal
import com.pj.ledger.domain.calculator.OverviewInputs
import kotlinx.coroutines.flow.combine

class OverviewRepository(
    jobs: EmploymentRepository,
    income: IncomeRepository,
    expenses: ExpenseRepository,
    private val plans: AllocationDao,
    private val goals: com.pj.ledger.data.local.dao.GoalDao
) {
    val targets = goals.observe()
    suspend fun save(goal: Goal) = goals.save(goal)
    suspend fun remove(goal: Goal) = goals.remove(goal)

    val inputs = combine(jobs.records, income.records, expenses.records, plans.observe(), targets, ::OverviewInputs)
    suspend fun save(plan: AllocationPlan) = plans.save(plan)
}
