package com.yoke.gainful.feature.account.entry

import com.yoke.gainful.feature.account.FakeAccountSessionController
import com.yoke.gainful.feature.account.FakeLocalAccountRepository
import com.yoke.gainful.model.LocalAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AccountEntryViewModelTest {
    private val account = LocalAccount(id = "account-1", username = "alice")

    @Test
    fun `empty password shows a required error without calling the controller`() =
        withViewModel { viewModel, controller ->
            viewModel.onIntent(AccountEntryIntent.SelectAccount(account))
            viewModel.onIntent(AccountEntryIntent.Submit)

            assertEquals(AccountEntryError.PasswordRequired, viewModel.uiState.value.error)
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `overlong password shows a too long error without calling the controller`() =
        withViewModel { viewModel, controller ->
            viewModel.onIntent(AccountEntryIntent.SelectAccount(account))
            viewModel.onIntent(AccountEntryIntent.SetPassword("a".repeat(129)))
            viewModel.onIntent(AccountEntryIntent.Submit)

            assertEquals(AccountEntryError.PasswordTooLong, viewModel.uiState.value.error)
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `whitespace only password is sent to the controller`() =
        withViewModel { viewModel, controller ->
            viewModel.onIntent(AccountEntryIntent.SelectAccount(account))
            viewModel.onIntent(AccountEntryIntent.SetPassword("        "))
            viewModel.onIntent(AccountEntryIntent.Submit)
            runCurrent()

            assertEquals(1, controller.enterAccountCalls)
            assertEquals("        ", controller.lastEnterPassword)
        }

    @Test
    fun `clearing the password shows a required error immediately`() =
        withViewModel { viewModel, controller ->
            viewModel.onIntent(AccountEntryIntent.SelectAccount(account))
            viewModel.onIntent(AccountEntryIntent.SetPassword("secret"))
            viewModel.onIntent(AccountEntryIntent.SetPassword(""))

            assertEquals(AccountEntryError.PasswordRequired, viewModel.uiState.value.error)
            assertEquals(0, controller.enterAccountCalls)
        }

    private fun withViewModel(
        controller: FakeAccountSessionController = FakeAccountSessionController(),
        block: suspend TestScope.(AccountEntryViewModel, FakeAccountSessionController) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val viewModel =
                AccountEntryViewModel(
                    localAccountRepository = FakeLocalAccountRepository(initial = listOf(account)),
                    accountSessionController = controller,
                )
            runCurrent()
            viewModel.onIntent(AccountEntryIntent.Open)
            block(viewModel, controller)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
