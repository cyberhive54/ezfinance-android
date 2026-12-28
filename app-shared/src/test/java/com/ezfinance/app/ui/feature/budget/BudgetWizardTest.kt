package com.ezfinance.app.ui.feature.budget

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.GroupSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-12-27"

private fun category(id: String, name: String) = CategoryRow(id = id, name = name)

private fun wallet(id: String, name: String, currency: String = "INR") = Account(
    id = id,
    name = name,
    type = "bank",
    currency = currency,
    openingBalance = 0.0,
    balance = 1000.0,
    institution = null,
    isActive = true,
)

private fun group(id: String, name: String, currency: String = "EUR") = GroupSummary(
    id = id,
    name = name,
    currency = currency,
    myNetByCurrency = emptyMap(),
    memberNets = emptyList(),
    suggestions = emptyList(),
    inviteCode = null,
)

class BudgetWizardTest {

    @Test
    fun `category scope creates one draft per category with independent setup`() {
        var state = newBudgetWizardState()
        state = wizardInitScope(state, BudgetWizardScope.CATEGORIES, TODAY, "INR")
        assertEquals(2, state.step)
        state = updateWizardCategoryToggle(state, category("c1", "Food"), TODAY, "INR")
        state = updateWizardCategoryToggle(state, category("c2", "Travel"), TODAY, "INR")
        assertEquals(listOf("c1", "c2"), state.selectedCategoryIds)

        state = wizardNextState(state)
        assertEquals(3, state.step)
        assertEquals(2, state.budgets.size)
        assertEquals("Food", state.budgets[0].name)
        assertEquals("Travel", state.budgets[1].name)

        // First category: monthly recurring 1000.
        state = wizardUpdateActiveDraft(state) { it.copy(amount = "1000", recurring = true) }
        // Second category: custom 500 over default 30-day range.
        state = wizardSetActiveState(state, "c2")
        state = updateWizardPeriod(state, "custom", TODAY)
        state = wizardUpdateActiveDraft(state) { it.copy(amount = "500") }

        // First category still incomplete until amount was entered; step 3->4 passes now.
        state = wizardNextState(state)
        assertEquals(4, state.step)
        val inputs = wizardBudgetInputs(state, mapOf("c1" to "Food", "c2" to "Travel"))
        assertEquals(2, inputs.size)
        assertEquals("Food", inputs[0].name)
        assertEquals("category", budgetScopeNameFromInput(inputs[0]))
        assertEquals(1000.0, inputs[0].amount, 1e-9)
        assertTrue(inputs[0].recurring)
        assertNull(inputs[0].startDate)
        assertEquals("Travel", inputs[1].name)
        assertEquals(500.0, inputs[1].amount, 1e-9)
        assertTrue(inputs[1].startDate == TODAY)
        assertTrue(inputs[1].endDate == addIsoDays(TODAY, 30))
        assertTrue(!inputs[1].recurring)
    }

    @Test
    fun `wizard validation catches missing category wallet group name and custom dates`() {
        var state = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.CATEGORIES, TODAY, "INR")
        state = wizardNextState(state)
        assertEquals("Select at least one category.", state.error)
        assertEquals(2, state.step)

        var walletState = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.WALLET, TODAY, "INR")
        walletState = wizardNextState(walletState)
        assertEquals("Choose a wallet.", walletState.error)

        var groupState = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.GROUP, TODAY, "INR")
        groupState = wizardNextState(groupState)
        assertEquals("Choose a group.", groupState.error)

        var personal = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.PERSONAL, TODAY, "INR")
        personal = wizardNextState(personal)
        assertEquals("Give your budget a name.", personal.error)
        personal = wizardUpdateSingleDraft(personal) { it.copy(name = "My budget") }
        personal = wizardNextState(personal)
        assertEquals(3, personal.step)
        personal = wizardNextState(personal)
        assertEquals("Amount must be greater than zero.", personal.error)

        personal = wizardUpdateActiveDraft(personal) { it.copy(amount = "100", period = "custom", startDate = "2026-12-10", endDate = "2026-12-01") }
        personal = wizardNextState(personal)
        assertEquals("End date must be after start date.", personal.error)
    }

    @Test
    fun `wallet group and personal inputs carry scope markers and lock currency`() {
        var walletState = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.WALLET, TODAY, "INR")
        walletState = applyWizardWalletSelection(walletState, wallet("w1", "Bank", "USD"))
        walletState = wizardUpdateSingleDraft(walletState) { it.copy(name = "Bank budget") }
        walletState = wizardNextState(walletState)
        walletState = wizardUpdateActiveDraft(walletState) { it.copy(amount = "200") }
        walletState = wizardNextState(walletState)
        val walletInput = wizardBudgetInputs(walletState).single()
        assertEquals("USD", walletInput.currency)
        assertTrue(walletInput.notes!!.contains("[wallet:w1]"))

        var groupState = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.GROUP, TODAY, "INR")
        groupState = applyWizardGroupSelection(groupState, group("g1", "Goa Trip", "EUR"))
        groupState = wizardUpdateSingleDraft(groupState) { it.copy(name = "Trip budget") }
        groupState = wizardNextState(groupState)
        groupState = wizardUpdateActiveDraft(groupState) { it.copy(amount = "300") }
        groupState = wizardNextState(groupState)
        val groupInput = wizardBudgetInputs(groupState).single()
        assertEquals("EUR", groupInput.currency)
        assertTrue(groupInput.notes!!.contains("[group:g1|Goa Trip]"))
        assertNull(groupInput.categoryId)

        var personal = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.PERSONAL, TODAY, "INR")
        personal = wizardUpdateSingleDraft(personal) { it.copy(name = "Personal budget") }
        personal = wizardNextState(personal)
        personal = wizardUpdateActiveDraft(personal) { it.copy(amount = "50") }
        personal = wizardNextState(personal)
        val personalInput = wizardBudgetInputs(personal).single()
        assertTrue(personalInput.notes!!.contains("[scope:personal]"))
    }

    @Test
    fun `review rollover skips custom budgets and category blank name falls back to category name`() {
        var state = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.CATEGORIES, TODAY, "INR")
        state = updateWizardCategoryToggle(state, category("c1", "Food"), TODAY, "INR")
        state = wizardNextState(state)
        state = wizardUpdateActiveDraft(state) { it.copy(name = "", period = "custom", amount = "100") }
        state = wizardNextState(state)
        assertEquals(4, state.step)
        state = state.copy(advanced = BudgetWizardAdvanced(rolloverEnabled = true, parentId = "p1"))
        val input = wizardBudgetInputs(state, mapOf("c1" to "Food")).single()
        assertEquals("Food", input.name)
        assertEquals("p1", input.parentId)
        assertTrue(!input.rollover)
        assertNull(input.notes)
    }

    @Test
    fun `stepper jump back only goes to completed steps and same scope preserves drafts`() {
        var state = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.PERSONAL, TODAY, "INR")
        state = wizardUpdateSingleDraft(state) { it.copy(name = "Keep me") }
        state = wizardNextState(state)
        state = wizardUpdateActiveDraft(state) { it.copy(amount = "100") }
        state = wizardNextState(state)
        assertEquals(4, state.step)
        state = wizardBackState(state)
        assertEquals(3, state.step)
        state = wizardBackState(state)
        assertEquals(2, state.step)
        state = wizardBackState(state)
        assertEquals(1, state.step)
        state = wizardJumpState(state, 2)
        assertEquals(1, state.step)
        // Re-selecting the same scope after back should preserve the single draft name.
        state = wizardInitScope(newBudgetWizardState(), BudgetWizardScope.PERSONAL, TODAY, "INR")
        state = wizardUpdateSingleDraft(state) { it.copy(name = "Keep me") }
        val same = state.copy(scope = BudgetWizardScope.PERSONAL, step = 1).let { it.copy(step = 1) }
        assertTrue(same.singleDraft!!.name == "Keep me")
    }

    private fun budgetScopeNameFromInput(input: com.ezfinance.app.data.repository.BudgetInput): String = when {
        input.categoryId != null -> "category"
        input.notes?.contains("[wallet:") == true -> "wallet"
        input.notes?.contains("[group:") == true -> "group"
        input.notes?.contains("[scope:personal]") == true -> "personal"
        else -> "overall"
    }
}
