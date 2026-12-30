package com.yoke.gainful.feature.account.login

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AccountSessionResult
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.feature.account.FakeAccountSessionController
import com.yoke.gainful.feature.account.FakeLocalAccountRepository
import com.yoke.gainful.feature.account.TestAuthRepository
import com.yoke.gainful.feature.account.credential.CredentialError
import com.yoke.gainful.feature.account.validation.AccountField
import com.yoke.gainful.feature.account.validation.AccountFieldError
import com.yoke.gainful.model.LocalAccount
import com.yoke.gainful.model.UserProfile
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    @Test
    fun `credential failures map to distinct login errors`() =
        runWithMain {
            val cases =
                listOf(
                    Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"),
                    Failure.Http(HttpStatusCode.Forbidden, "Forbidden"),
                    Failure.Http(HttpStatusCode.Conflict, "Conflict"),
                    Failure.Http(HttpStatusCode.TooManyRequests, "Too many requests", retryAfter = 30),
                    Failure.Http(HttpStatusCode.InternalServerError, "Server error"),
                    Failure.Transport.Timeout(),
                    Failure.Transport.Network(),
                    Failure.Http(HttpStatusCode.PayloadTooLarge, "Too large"),
                    Failure.Http(HttpStatusCode.UnsupportedMediaType, "Unsupported"),
                )
            for (failure in cases) {
                val controller =
                    FakeAccountSessionController().apply {
                        enterAccountResult = AccountSessionResult.Failed(failure)
                    }
                val viewModel = createViewModel(controller = controller)

                fillCredentials(viewModel)
                viewModel.onIntent(LoginIntent.Submit)
                runCurrent()

                val state = viewModel.uiState.value
                val expected =
                    if (failure is Failure.Http && failure.status == HttpStatusCode.Unauthorized) {
                        CredentialError.InvalidCredentials
                    } else {
                        CredentialError.Failed(failure)
                    }
                assertEquals(LoginError.Credential(expected), state.error)
                assertFalse(state.loginSuccess)
                assertEquals(1, controller.enterAccountCalls)
            }
        }

    @Test
    fun `successful login marks loginSuccess and clears error`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertTrue(state.loginSuccess)
            assertNull(state.error)
            assertFalse(state.isLoading)
            assertEquals(1, controller.enterAccountCalls)
        }

    @Test
    fun `email identifier is forwarded to the session controller`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)

            viewModel.onIntent(LoginIntent.SetIdentifier("alice@example.com"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.loginSuccess)
            assertEquals("alice@example.com", controller.lastEnterIdentifier)
        }

    @Test
    fun `session expired result maps to session expired error`() =
        runWithMain {
            val controller =
                FakeAccountSessionController().apply {
                    enterAccountResult = AccountSessionResult.SessionExpired
                }
            val viewModel = createViewModel(controller = controller)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(LoginError.Credential(CredentialError.SessionExpired), state.error)
            assertFalse(state.loginSuccess)
        }

    @Test
    fun `blank credentials show field errors without calling controller`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.error)
            assertEquals(AccountFieldError.Required, state.visibleFieldErrors[AccountField.Identifier])
            assertEquals(AccountFieldError.Required, state.visibleFieldErrors[AccountField.Password])
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `showSessionExpired sets session expired error`() =
        runWithMain {
            val viewModel = createViewModel()

            viewModel.showSessionExpired()

            assertEquals(
                LoginError.Credential(CredentialError.SessionExpired),
                viewModel.uiState.value.error,
            )
        }

    @Test
    fun `signed in current username is rejected without calling login`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(repository = authenticatedRepository(), controller = controller)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(LoginError.AlreadySignedIn, state.error)
            assertFalse(state.isLoading)
            assertFalse(state.loginSuccess)
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `signed in current email is rejected without calling login`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(repository = authenticatedRepository(), controller = controller)

            viewModel.onIntent(LoginIntent.SetIdentifier(" ALICE@example.com "))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(LoginError.AlreadySignedIn, viewModel.uiState.value.error)
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `signed in different account still signs in`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(repository = authenticatedRepository(), controller = controller)

            viewModel.onIntent(LoginIntent.SetIdentifier("bob"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            val state = viewModel.uiState.value
            assertNull(state.error)
            assertTrue(state.loginSuccess)
            assertEquals(1, controller.enterAccountCalls)
        }

    @Test
    fun `duplicate submit while login is in progress is ignored`() =
        runWithMain {
            val gate = CompletableDeferred<Unit>()
            val controller =
                FakeAccountSessionController().apply {
                    enterAccountGate = gate
                }
            val viewModel = createViewModel(controller = controller)

            fillCredentials(viewModel)
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(1, controller.enterAccountCalls)
            assertTrue(viewModel.uiState.value.isLoading)

            gate.complete(Unit)
            runCurrent()

            assertTrue(viewModel.uiState.value.loginSuccess)
            assertFalse(viewModel.uiState.value.isLoading)
        }

    @Test
    fun `session expired prompt is shown once per expiry event`() =
        runWithMain {
            val viewModel = createViewModel()

            viewModel.showSessionExpired(1L)
            assertEquals(
                LoginError.Credential(CredentialError.SessionExpired),
                viewModel.uiState.value.error,
            )
            viewModel.onIntent(LoginIntent.ClearError)
            viewModel.showSessionExpired(1L)
            assertNull(viewModel.uiState.value.error)

            viewModel.showSessionExpired(2L)
            assertEquals(
                LoginError.Credential(CredentialError.SessionExpired),
                viewModel.uiState.value.error,
            )
        }

    @Test
    fun `saved accounts are loaded and selection is derived from username`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(
                    listOf(
                        LocalAccount(id = "1", username = "alice"),
                        LocalAccount(id = "2", username = "bob"),
                    ),
                )
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()

            assertEquals(
                listOf("alice", "bob"),
                viewModel.uiState.value.savedAccounts.map { it.username },
            )
            assertNull(viewModel.uiState.value.selectedAccount)

            viewModel.onIntent(LoginIntent.SetIdentifier("alice"))
            assertEquals("alice", viewModel.uiState.value.selectedAccount)

            viewModel.onIntent(LoginIntent.SetIdentifier("charlie"))
            assertNull(viewModel.uiState.value.selectedAccount)
        }

    @Test
    fun `initial username selects a matching saved account without clearing session expiry`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(
                    listOf(
                        LocalAccount(id = "1", username = "alice"),
                        LocalAccount(id = "2", username = "bob"),
                    ),
                )
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()
            viewModel.showSessionExpired()

            viewModel.onIntent(LoginIntent.SetInitialIdentifier("alice"))
            viewModel.onIntent(LoginIntent.SetIdentifier("alice"))

            val state = viewModel.uiState.value
            assertEquals("alice", state.identifier)
            assertEquals("alice", state.selectedAccount)
            assertEquals(LoginError.Credential(CredentialError.SessionExpired), state.error)
        }

    @Test
    fun `initial email prefill does not select a saved account`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(
                    listOf(
                        LocalAccount(id = "1", username = "alice"),
                        LocalAccount(id = "2", username = "bob"),
                    ),
                )
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()

            viewModel.onIntent(LoginIntent.SetInitialIdentifier("alice@example.com"))

            val state = viewModel.uiState.value
            assertEquals("alice@example.com", state.identifier)
            assertNull(state.selectedAccount)
        }

    @Test
    fun `selecting a different saved account clears password and error`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(
                    listOf(
                        LocalAccount(id = "1", username = "alice"),
                        LocalAccount(id = "2", username = "bob"),
                    ),
                )
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()
            viewModel.onIntent(LoginIntent.SetPassword("old-password"))
            viewModel.showSessionExpired()

            viewModel.onIntent(LoginIntent.SelectAccount("alice"))

            val state = viewModel.uiState.value
            assertEquals("alice", state.identifier)
            assertEquals("", state.password)
            assertEquals("alice", state.selectedAccount)
            assertNull(state.error)
        }

    @Test
    fun `selecting the same account preserves password`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(listOf(LocalAccount(id = "1", username = "alice")))
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()
            viewModel.onIntent(LoginIntent.SelectAccount("alice"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            viewModel.onIntent(LoginIntent.SelectAccount("alice"))

            assertEquals("password1", viewModel.uiState.value.password)
        }

    @Test
    fun `selecting new account clears username password and selection`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(listOf(LocalAccount(id = "1", username = "alice")))
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()
            viewModel.onIntent(LoginIntent.SelectAccount("alice"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            viewModel.onIntent(LoginIntent.SelectNewAccount)

            val state = viewModel.uiState.value
            assertEquals("", state.identifier)
            assertEquals("", state.password)
            assertNull(state.selectedAccount)
        }

    @Test
    fun `clearing username preserves password and clears selection`() =
        runWithMain {
            val localAccounts =
                FakeLocalAccountRepository(listOf(LocalAccount(id = "1", username = "alice")))
            val viewModel = createViewModel(localAccounts = localAccounts)
            runCurrent()
            viewModel.onIntent(LoginIntent.SelectAccount("alice"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            viewModel.onIntent(LoginIntent.ClearIdentifier)

            val state = viewModel.uiState.value
            assertEquals("", state.identifier)
            assertEquals("password1", state.password)
            assertNull(state.selectedAccount)
        }

    @Test
    fun `editing a credential clears the current error`() =
        runWithMain {
            val viewModel = createViewModel()
            viewModel.showSessionExpired()

            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            assertNull(viewModel.uiState.value.error)
        }

    @Test
    fun `local validation and server credential errors expose their fields`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            assertEquals(
                setOf(AccountField.Identifier, AccountField.Password),
                viewModel.uiState.value.visibleFieldErrors.keys,
            )

            viewModel.onIntent(LoginIntent.SetIdentifier("alice"))
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            assertEquals(
                setOf(AccountField.Password),
                viewModel.uiState.value.visibleFieldErrors.keys,
            )

            controller.enterAccountResult =
                AccountSessionResult.Failed(Failure.Http(HttpStatusCode.Unauthorized, "Unauthorized"))
            viewModel.onIntent(LoginIntent.SetPassword("wrong"))
            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()
            val state = viewModel.uiState.value
            assertEquals(
                LoginError.Credential(CredentialError.InvalidCredentials),
                state.error,
            )
            assertTrue(state.visibleFieldErrors.isEmpty())
        }

    @Test
    fun `editing a field validates it immediately`() =
        runWithMain {
            val viewModel = createViewModel()

            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            viewModel.onIntent(LoginIntent.SetIdentifier("   "))
            assertEquals(
                AccountFieldError.Required,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Identifier],
            )
            assertNull(viewModel.uiState.value.visibleFieldErrors[AccountField.Password])

            viewModel.onIntent(LoginIntent.SetPassword("password1"))
            assertNull(viewModel.uiState.value.visibleFieldErrors[AccountField.Password])
            viewModel.onIntent(LoginIntent.SetPassword(""))
            assertEquals(
                AccountFieldError.Required,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Password],
            )
        }

    @Test
    fun `overlong login password is rejected locally`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)
            viewModel.onIntent(LoginIntent.SetIdentifier("alice"))
            viewModel.onIntent(LoginIntent.SetPassword("a".repeat(129)))

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(
                AccountFieldError.PasswordTooLong,
                viewModel.uiState.value.visibleFieldErrors[AccountField.Password],
            )
            assertEquals(0, controller.enterAccountCalls)
        }

    @Test
    fun `whitespace only password is sent to the controller`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)
            viewModel.onIntent(LoginIntent.SetIdentifier("alice"))
            viewModel.onIntent(LoginIntent.SetPassword("        "))

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(1, controller.enterAccountCalls)
            assertEquals("        ", controller.lastEnterPassword)
        }

    @Test
    fun `legacy identifier is forwarded without registration format validation`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)
            viewModel.onIntent(LoginIntent.SetIdentifier("legacy user"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertEquals(1, controller.enterAccountCalls)
            assertEquals("legacy user", controller.lastEnterIdentifier)
        }

    @Test
    fun `chinese username is forwarded without a local format error`() =
        runWithMain {
            val controller = FakeAccountSessionController()
            val viewModel = createViewModel(controller = controller)
            viewModel.onIntent(LoginIntent.SetIdentifier("张三"))
            viewModel.onIntent(LoginIntent.SetPassword("password1"))

            viewModel.onIntent(LoginIntent.Submit)
            runCurrent()

            assertTrue(viewModel.uiState.value.visibleFieldErrors.isEmpty())
            assertEquals(1, controller.enterAccountCalls)
            assertEquals("张三", controller.lastEnterIdentifier)
        }

    private fun createViewModel(
        repository: TestAuthRepository = TestAuthRepository(),
        controller: FakeAccountSessionController = FakeAccountSessionController(),
        localAccounts: FakeLocalAccountRepository = FakeLocalAccountRepository(),
    ): LoginViewModel = LoginViewModel(repository, controller, localAccounts)

    private fun fillCredentials(viewModel: LoginViewModel) {
        viewModel.onIntent(LoginIntent.SetIdentifier("alice"))
        viewModel.onIntent(LoginIntent.SetPassword("password1"))
    }

    private fun authenticatedRepository(): TestAuthRepository {
        val profile =
            UserProfile(
                id = "user-1",
                username = "alice",
                email = "alice@example.com",
            )
        return TestAuthRepository().apply {
            authState.value = AuthState.Authenticated(profile)
            userProfile.value = profile
        }
    }

    private fun runWithMain(block: suspend TestScope.() -> Unit) =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            try {
                block()
            } finally {
                Dispatchers.resetMain()
            }
        }
}
