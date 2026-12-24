package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.api.Failure

sealed interface ProfileIntent {
    data object StartNicknameEdit : ProfileIntent

    data object CancelNicknameEdit : ProfileIntent

    data class SetNicknameDraft(val value: String) : ProfileIntent

    data object SaveNickname : ProfileIntent

    data object RefreshSessions : ProfileIntent

    data class RevokeSession(val sessionId: String) : ProfileIntent

    data object RequestLogout : ProfileIntent

    data object DismissLogout : ProfileIntent

    data object ConfirmLogout : ProfileIntent
}

sealed interface NicknameEditError {
    data object Empty : NicknameEditError

    data object TooLong : NicknameEditError

    data object Invalid : NicknameEditError

    data class Failed(val failure: Failure) : NicknameEditError
}

sealed interface ProfileEvent {
    data object NicknameSaved : ProfileEvent

    data object SessionRevoked : ProfileEvent
}
