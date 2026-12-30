package com.yoke.gainful.feature.account.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.api.rest.AccountRules
import com.yoke.gainful.designsystem.components.GainfulDialog
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTextField
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.components.rememberTextFieldStateWithCallback
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.interaction.gainfulListRowClickable
import com.yoke.gainful.designsystem.platform.platformImePadding
import com.yoke.gainful.feature.account.components.AccountRow
import com.yoke.gainful.feature.account.components.AccountSection
import com.yoke.gainful.feature.account.components.AccountStatusBadge
import com.yoke.gainful.feature.account.components.AccountStatusTone
import com.yoke.gainful.feature.account.entry.AccountEntryIntent
import com.yoke.gainful.feature.account.entry.AccountEntrySheet
import com.yoke.gainful.feature.account.entry.AccountEntryViewModel
import com.yoke.gainful.file.ImagePickResult
import com.yoke.gainful.file.isCameraAvailable
import com.yoke.gainful.file.rememberCameraLauncher
import com.yoke.gainful.file.rememberImagePickerLauncher
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.ui.AutoSizeText
import com.yoke.gainful.ui.GainfulModalSnackbarHost
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.ProfileAvatar
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.formatDateText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.designsystem.generated.resources.ic_calendar
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_edit_pen
import gainful.core.designsystem.generated.resources.ic_logout
import gainful.core.designsystem.generated.resources.ic_shield
import gainful.core.designsystem.generated.resources.ic_user
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.avatar_error_camera
import gainful.feature.account.generated.resources.avatar_error_image_load
import gainful.feature.account.generated.resources.avatar_error_image_process
import gainful.feature.account.generated.resources.avatar_error_save
import gainful.feature.account.generated.resources.avatar_error_source_too_large
import gainful.feature.account.generated.resources.avatar_error_too_large
import gainful.feature.account.generated.resources.avatar_error_unsupported_type
import gainful.feature.account.generated.resources.avatar_history_title
import gainful.feature.account.generated.resources.profile_account_actions
import gainful.feature.account.generated.resources.profile_account_info
import gainful.feature.account.generated.resources.profile_account_security
import gainful.feature.account.generated.resources.profile_account_security_desc
import gainful.feature.account.generated.resources.profile_account_security_section
import gainful.feature.account.generated.resources.profile_avatar_change
import gainful.feature.account.generated.resources.profile_avatar_set
import gainful.feature.account.generated.resources.profile_avatar_updated
import gainful.feature.account.generated.resources.profile_back
import gainful.feature.account.generated.resources.profile_basic_info
import gainful.feature.account.generated.resources.profile_email_pending
import gainful.feature.account.generated.resources.profile_email_verified
import gainful.feature.account.generated.resources.profile_logout
import gainful.feature.account.generated.resources.profile_logout_cancel
import gainful.feature.account.generated.resources.profile_logout_confirm
import gainful.feature.account.generated.resources.profile_logout_confirm_body
import gainful.feature.account.generated.resources.profile_logout_confirm_title
import gainful.feature.account.generated.resources.profile_logout_desc
import gainful.feature.account.generated.resources.profile_logout_error
import gainful.feature.account.generated.resources.profile_logout_in_progress
import gainful.feature.account.generated.resources.profile_logout_pending_watchlist
import gainful.feature.account.generated.resources.profile_nickname_cancel
import gainful.feature.account.generated.resources.profile_nickname_count
import gainful.feature.account.generated.resources.profile_nickname_edit
import gainful.feature.account.generated.resources.profile_nickname_error_empty
import gainful.feature.account.generated.resources.profile_nickname_error_invalid
import gainful.feature.account.generated.resources.profile_nickname_error_too_long
import gainful.feature.account.generated.resources.profile_nickname_label
import gainful.feature.account.generated.resources.profile_nickname_placeholder
import gainful.feature.account.generated.resources.profile_nickname_save
import gainful.feature.account.generated.resources.profile_nickname_saving
import gainful.feature.account.generated.resources.profile_nickname_updated
import gainful.feature.account.generated.resources.profile_registered_at
import gainful.feature.account.generated.resources.profile_switch_account
import gainful.feature.account.generated.resources.profile_switch_account_desc
import gainful.feature.account.generated.resources.profile_title
import gainful.feature.account.generated.resources.profile_username
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun ProfileScreen(
    profileViewModel: ProfileViewModel,
    avatarEditorViewModel: AvatarEditorViewModel,
    avatarHistoryViewModel: AvatarHistoryViewModel,
    accountEntryViewModel: AccountEntryViewModel,
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    onNavigateToAccountSecurity: () -> Unit,
) {
    val profileState by profileViewModel.uiState.collectAsState()
    val avatarState by avatarEditorViewModel.uiState.collectAsState()
    val avatarHistoryState by avatarHistoryViewModel.uiState.collectAsState()
    val accountEntryState by accountEntryViewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isWide = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

    val nicknameUpdated = stringResource(Res.string.profile_nickname_updated)
    val avatarUpdated = stringResource(Res.string.profile_avatar_updated)
    val avatarError = avatarState.error
    val avatarErrorText = avatarErrorText(avatarError)
    val nicknameFailure = profileState.nicknameError as? NicknameEditError.Failed
    val nicknameFailureText = nicknameFailure?.let { failureMessageText(it.failure) }

    val cameraAvailable = isCameraAvailable()
    var openSourceAfterHistory by remember { mutableStateOf(false) }
    val imagePicker =
        rememberImagePickerLauncher { result ->
            avatarEditorViewModel.onIntent(
                AvatarEditorIntent.ImagePicked(result, AvatarImageSource.Gallery),
            )
        }
    val cameraLauncher =
        rememberCameraLauncher(
            onResult = { result ->
                if (result == ImagePickResult.Failed) {
                    avatarEditorViewModel.onIntent(AvatarEditorIntent.CameraFailed)
                } else {
                    avatarEditorViewModel.onIntent(
                        AvatarEditorIntent.ImagePicked(result, AvatarImageSource.Camera),
                    )
                }
            },
            accountId = profileState.profile?.id,
        )
    val openAvatarSource = {
        if (cameraAvailable) {
            avatarEditorViewModel.onIntent(AvatarEditorIntent.OpenSourceSheet)
        } else if (avatarState.canPickAvatar) {
            imagePicker.launch()
        }
    }

    LaunchedEffect(profileViewModel) {
        profileViewModel.events.collect { event ->
            when (event) {
                ProfileEvent.NicknameSaved -> {
                    snackbarHostState.showGainfulSnackbar(
                        message = nicknameUpdated,
                        tone = SnackbarTone.Success,
                    )
                }

                ProfileEvent.LoggedOut -> {
                    onBack()
                }
            }
        }
    }
    LaunchedEffect(avatarEditorViewModel) {
        avatarEditorViewModel.events.collect { event ->
            when (event) {
                AvatarEditorEvent.Updated -> {
                    snackbarHostState.showGainfulSnackbar(
                        message = avatarUpdated,
                        tone = SnackbarTone.Success,
                    )
                }
            }
        }
    }
    LaunchedEffect(avatarError, avatarState.cropOpen) {
        if (avatarError != null && !avatarState.cropOpen) {
            snackbarHostState.showGainfulSnackbar(
                message = avatarErrorText,
                tone = SnackbarTone.Error,
            )
            avatarEditorViewModel.onIntent(AvatarEditorIntent.ClearError)
        }
    }
    LaunchedEffect(avatarHistoryState.isOpen) {
        if (!avatarHistoryState.isOpen && openSourceAfterHistory) {
            openSourceAfterHistory = false
            openAvatarSource()
        }
    }
    LaunchedEffect(profileState.nicknameError) {
        if (nicknameFailure != null && nicknameFailureText != null) {
            snackbarHostState.showGainfulSnackbar(
                message = nicknameFailureText,
                tone = SnackbarTone.Error,
            )
        }
    }
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = !isWide && avatarState.cropOpen,
        onBackCompleted = {
            if (!avatarState.isUploading) {
                avatarEditorViewModel.onIntent(AvatarEditorIntent.DismissCrop)
            }
        },
    )

    Box(modifier = Modifier.fillMaxSize()) {
        ProfileContent(
            state = profileState,
            onBack = onBack,
            onStartNicknameEdit = { profileViewModel.onIntent(ProfileIntent.StartNicknameEdit) },
            onCancelNicknameEdit = { profileViewModel.onIntent(ProfileIntent.CancelNicknameEdit) },
            onNicknameDraftChange = { profileViewModel.onIntent(ProfileIntent.SetNicknameDraft(it)) },
            onSaveNickname = { profileViewModel.onIntent(ProfileIntent.SaveNickname) },
            onPickAvatar = openAvatarSource,
            onOpenAvatarHistory = {
                avatarHistoryViewModel.onIntent(AvatarHistoryIntent.Open)
            },
            onOpenAccountSwitcher = { accountEntryViewModel.onIntent(AccountEntryIntent.Open) },
            onNavigateToAccountSecurity = onNavigateToAccountSecurity,
            onRequestLogout = { profileViewModel.onIntent(ProfileIntent.RequestLogout) },
        )

        if (avatarState.sourceSheetVisible) {
            AvatarSourceSheet(
                hasAvatar = !profileState.profile?.avatarUrl.isNullOrBlank(),
                onTakePhoto = { cameraLauncher.launch() },
                onPickFromGallery = { imagePicker.launch() },
                onDismiss = { avatarEditorViewModel.onIntent(AvatarEditorIntent.DismissSourceSheet) },
            )
        }

        AvatarHistorySheet(
            viewModel = avatarHistoryViewModel,
            accountId = profileState.profile?.id,
            onChangeAvatar = {
                openSourceAfterHistory = true
                avatarHistoryViewModel.onIntent(AvatarHistoryIntent.Dismiss)
            },
        )

        if (accountEntryState.isOpen) {
            AccountEntrySheet(
                uiState = accountEntryState,
                onIntent = accountEntryViewModel::onIntent,
                onAddAccount = onAddAccount,
            )
        }

        if (avatarState.isPreparing) {
            PreparingOverlay()
        }

        val sourceBytes = avatarState.sourceBytes
        if (avatarState.cropOpen && sourceBytes != null) {
            AvatarCropHost(
                isWide = isWide,
                sourceBytes = sourceBytes,
                zoom = avatarState.zoom,
                offsetX = avatarState.offsetX,
                offsetY = avatarState.offsetY,
                isUploading = avatarState.isUploading,
                error = avatarState.error,
                imageSource = avatarState.imageSource,
                onDismiss = { avatarEditorViewModel.onIntent(AvatarEditorIntent.DismissCrop) },
                onRetake = {
                    avatarEditorViewModel.onIntent(AvatarEditorIntent.DismissCrop)
                    cameraLauncher.launch()
                },
                onZoom = { avatarEditorViewModel.onIntent(AvatarEditorIntent.SetZoom(it)) },
                onOffset = { x, y -> avatarEditorViewModel.onIntent(AvatarEditorIntent.SetOffset(x, y)) },
                onReset = { avatarEditorViewModel.onIntent(AvatarEditorIntent.ResetCrop) },
                onConfirm = { crop -> avatarEditorViewModel.onIntent(AvatarEditorIntent.Confirm(crop)) },
                onImageLoadFailed = { avatarEditorViewModel.onIntent(AvatarEditorIntent.ImageLoadFailed) },
            )
        }

        if (profileState.showLogoutConfirm) {
            ProfileLogoutDialog(
                inProgress = profileState.logoutInProgress,
                error = profileState.logoutError,
                pendingWatchlistChanges = profileState.pendingWatchlistChanges,
                onDismiss = { profileViewModel.onIntent(ProfileIntent.DismissLogout) },
                onConfirm = { profileViewModel.onIntent(ProfileIntent.ConfirmLogout) },
            )
        }
    }
}

@Composable
private fun ProfileContent(
    state: ProfileUiState,
    onBack: () -> Unit,
    onStartNicknameEdit: () -> Unit,
    onCancelNicknameEdit: () -> Unit,
    onNicknameDraftChange: (String) -> Unit,
    onSaveNickname: () -> Unit,
    onPickAvatar: () -> Unit,
    onOpenAvatarHistory: () -> Unit,
    onOpenAccountSwitcher: () -> Unit,
    onNavigateToAccountSecurity: () -> Unit,
    onRequestLogout: () -> Unit,
) {
    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.profile_title),
                navigationIcon = { ProfileBackButton(onClick = onBack) },
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .platformImePadding()
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            ProfileHero(
                profile = state.profile,
                onAvatarClick = onPickAvatar,
                onHistoryClick = onOpenAvatarHistory,
            )
            ProfileSection(title = stringResource(Res.string.profile_basic_info)) {
                NicknameSection(
                    profile = state.profile,
                    editing = state.nicknameEditing,
                    draft = state.nicknameDraft,
                    saving = state.nicknameSaving,
                    error = state.nicknameError,
                    onStartEdit = onStartNicknameEdit,
                    onCancel = onCancelNicknameEdit,
                    onDraftChange = onNicknameDraftChange,
                    onSave = onSaveNickname,
                )
            }
            AccountSection(title = stringResource(Res.string.profile_account_security_section)) {
                AccountRow(
                    icon = DsRes.drawable.ic_shield,
                    title = stringResource(Res.string.profile_account_security),
                    subtitle = stringResource(Res.string.profile_account_security_desc),
                    badge = {
                        val verified = state.profile?.emailVerifiedAt != null
                        AccountStatusBadge(
                            text =
                                stringResource(
                                    if (verified) {
                                        Res.string.profile_email_verified
                                    } else {
                                        Res.string.profile_email_pending
                                    },
                                ),
                            tone = if (verified) AccountStatusTone.SUCCESS else AccountStatusTone.PENDING,
                        )
                    },
                    showChevron = true,
                    onClick = onNavigateToAccountSecurity,
                )
            }
            ProfileSection(title = stringResource(Res.string.profile_account_info)) {
                AccountInfoSection(profile = state.profile)
            }
            ProfileSection(title = stringResource(Res.string.profile_account_actions)) {
                ProfileActionRow(
                    icon = DsRes.drawable.ic_user,
                    title = stringResource(Res.string.profile_switch_account),
                    subtitle = stringResource(Res.string.profile_switch_account_desc),
                    onClick = onOpenAccountSwitcher,
                )
                ProfileDivider()
                ProfileActionRow(
                    icon = DsRes.drawable.ic_logout,
                    title = stringResource(Res.string.profile_logout),
                    subtitle = stringResource(Res.string.profile_logout_desc),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onRequestLogout,
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: DrawableResource,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .gainfulListRowClickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = tint,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color =
                    if (tint == MaterialTheme.colorScheme.error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProfileLogoutDialog(
    inProgress: Boolean,
    error: Boolean,
    pendingWatchlistChanges: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val logoutErrorText = stringResource(Res.string.profile_logout_error)

    LaunchedEffect(error) {
        if (error) {
            snackbarHostState.showGainfulSnackbar(
                message = logoutErrorText,
                tone = SnackbarTone.Error,
            )
        }
    }

    GainfulDialog(
        onDismiss = { if (!inProgress) onDismiss() },
        title = stringResource(Res.string.profile_logout_confirm_title),
        feedback = { GainfulModalSnackbarHost(snackbarHostState) },
        content = {
            Text(
                text = stringResource(Res.string.profile_logout_confirm_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            if (pendingWatchlistChanges) {
                Text(
                    text = stringResource(Res.string.profile_logout_pending_watchlist),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.profile_logout_cancel),
                    modifier = Modifier.weight(1f),
                    onClick = { if (!inProgress) onDismiss() },
                )
                PrimaryButton(
                    label =
                        stringResource(
                            if (inProgress) {
                                Res.string.profile_logout_in_progress
                            } else {
                                Res.string.profile_logout_confirm
                            },
                        ),
                    modifier = Modifier.weight(1f),
                    enabled = !inProgress,
                    onClick = onConfirm,
                )
            }
        },
    )
}

@Composable
internal fun ProfileBackButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    ProfileIconButton(
        icon = DsRes.drawable.ic_chevron_left,
        contentDescription = stringResource(Res.string.profile_back),
        onClick = onClick,
        enabled = enabled,
    )
}

@Composable
internal fun ProfileIconButton(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    bordered: Boolean = false,
    iconSize: Dp = 18.dp,
) {
    GainfulPlainTooltip(text = contentDescription) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (bordered) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        } else {
                            Modifier
                        },
                    ).gainfulClickable(shape = CircleShape, enabled = enabled, onClick = onClick)
                    .alpha(if (enabled) 1f else 0.45f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProfileHero(
    profile: UserProfile?,
    onAvatarClick: () -> Unit,
    onHistoryClick: () -> Unit,
) {
    val avatarUrl = profile?.avatarUrl
    val displayName = profile?.displayName.orEmpty()
    val username = profile?.username.orEmpty()
    val actionLabel =
        stringResource(
            if (!avatarUrl.isNullOrBlank()) Res.string.profile_avatar_change else Res.string.profile_avatar_set,
        )
    val shape = MaterialTheme.shapes.large
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .drawBehind {
                    drawRect(
                        brush =
                            Brush.radialGradient(
                                colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(size.width * 0.94f, 0f),
                                radius = size.width * 0.46f,
                            ),
                    )
                    drawCircle(
                        color = primary.copy(alpha = 0.12f),
                        radius = 60.dp.toPx(),
                        center = Offset(size.width - 58.dp.toPx(), -62.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier.gainfulClickable(
                    shape = CircleShape,
                    onClickLabel = actionLabel,
                    onClick = onAvatarClick,
                ).size(84.dp)
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.08f))
                    .border(1.dp, primary.copy(alpha = 0.45f), CircleShape)
                    .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            ProfileAvatar(
                avatarUrl = avatarUrl,
                accountId = profile?.id,
                size = 76.dp,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            AutoSizeText(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 22.sp,
                minFontSize = 14.sp,
                textAlign = TextAlign.Start,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "@$username",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ProfileActionButton(label = actionLabel, onClick = onAvatarClick)
            ProfileActionButton(
                label = stringResource(Res.string.avatar_history_title),
                onClick = onHistoryClick,
            )
        }
    }
}

@Composable
private fun ProfileActionButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .gainfulClickable(shape = CircleShape, onClick = onClick)
                .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ProfileSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.large,
                    ),
            content = content,
        )
    }
}

@Composable
private fun NicknameSection(
    profile: UserProfile?,
    editing: Boolean,
    draft: String,
    saving: Boolean,
    error: NicknameEditError?,
    onStartEdit: () -> Unit,
    onCancel: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(editing) {
        if (!editing) {
            focusManager.clearFocus()
        }
    }
    AnimatedContent(
        targetState = editing,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = {
            (
                fadeIn(tween(durationMillis = 180)) +
                    expandVertically(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    )
            ) togetherWith (
                fadeOut(tween(durationMillis = 120)) +
                    shrinkVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    )
            ) using SizeTransform(clip = true)
        },
        contentAlignment = Alignment.TopStart,
        label = "nicknameEditTransition",
    ) { isEditing ->
        if (!isEditing) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.profile_nickname_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .gainfulClickable(shape = CircleShape, onClick = onStartEdit)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_edit_pen),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(Res.string.profile_nickname_edit),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                AutoSizeText(
                    text = profile?.displayName.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 18.sp,
                    minFontSize = 12.sp,
                    textAlign = TextAlign.Start,
                )
            }
        } else {
            NicknameEditor(
                currentName = profile?.displayName.orEmpty(),
                draft = draft,
                saving = saving,
                error = error,
                onDraftChange = onDraftChange,
                onCancel = onCancel,
                onSave = onSave,
            )
        }
    }
}

@Composable
private fun NicknameEditor(
    currentName: String,
    draft: String,
    saving: Boolean,
    error: NicknameEditError?,
    onDraftChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val textState =
        rememberTextFieldStateWithCallback(
            initialText = draft,
            onTextChanged = onDraftChange,
        )
    var focused by remember { mutableStateOf(false) }
    val canSave = canSaveNickname(saving, error, draft, currentName)
    val saveCurrent = {
        onDraftChange(textState.text.toString())
        onSave()
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.profile_nickname_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text =
                    stringResource(
                        Res.string.profile_nickname_count,
                        textState.text.length,
                        AccountRules.NICKNAME_MAX_LENGTH,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        GainfulTextField(
            state = textState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        if (focused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        MaterialTheme.shapes.small,
                    )
                    .padding(horizontal = 16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            inputTransformation = InputTransformation.maxLengthTrim(AccountRules.NICKNAME_MAX_LENGTH),
            onKeyboardAction = { performDefaultAction ->
                if (canSave) {
                    saveCurrent()
                } else {
                    performDefaultAction()
                }
            },
            placeholder = stringResource(Res.string.profile_nickname_placeholder),
            textStyle =
                MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            enabled = !saving,
        )
        error?.let {
            Spacer(modifier = Modifier.height(8.dp))
            NicknameErrorText(error = it)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryButton(
                label = stringResource(Res.string.profile_nickname_cancel),
                modifier =
                    Modifier
                        .weight(1f)
                        .alpha(if (saving) 0.5f else 1f),
                height = 40.dp,
                onClick = { if (!saving) onCancel() },
            )
            PrimaryButton(
                label =
                    stringResource(
                        if (saving) Res.string.profile_nickname_saving else Res.string.profile_nickname_save,
                    ),
                modifier = Modifier.weight(1f),
                height = 40.dp,
                enabled = canSave,
                onClick = saveCurrent,
            )
        }
    }
}

internal fun canSaveNickname(
    saving: Boolean,
    error: NicknameEditError?,
    draft: String,
    currentName: String,
): Boolean {
    val normalized = draft.trim()
    return !saving &&
        (error == null || error is NicknameEditError.Failed) &&
        normalized.isNotEmpty() &&
        normalized != currentName
}

@Composable
private fun NicknameErrorText(error: NicknameEditError) {
    when (error) {
        NicknameEditError.Empty -> {
            Text(
                text = stringResource(Res.string.profile_nickname_error_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        NicknameEditError.TooLong -> {
            Text(
                text =
                    stringResource(
                        Res.string.profile_nickname_error_too_long,
                        AccountRules.NICKNAME_MAX_LENGTH,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        NicknameEditError.Invalid -> {
            Text(
                text = stringResource(Res.string.profile_nickname_error_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        is NicknameEditError.Failed -> {
            Unit
        }
    }
}

@Composable
private fun AccountInfoSection(profile: UserProfile?) {
    Column {
        ProfileInfoRow(
            icon = DsRes.drawable.ic_user,
            label = stringResource(Res.string.profile_username),
            value = profile?.username.orEmpty().ifBlank { "—" },
        )
        ProfileDivider()
        ProfileInfoRow(
            icon = DsRes.drawable.ic_calendar,
            label = stringResource(Res.string.profile_registered_at),
            value = formatRegistrationDate(profile?.createdAt ?: 0L),
        )
    }
}

@Composable
private fun ProfileInfoRow(
    icon: DrawableResource,
    label: String,
    value: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.4f),
        )
    }
}

@Composable
internal fun ProfileDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun formatRegistrationDate(createdAt: Long): String {
    if (createdAt <= 0L) return "—"
    return Instant
        .fromEpochMilliseconds(createdAt)
        .toLocalDateTime(LocalTimeZone.current)
        .date
        .formatDateText()
}

@Composable
private fun PreparingOverlay() {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(32.dp),
        )
    }
}

@Composable
internal fun avatarErrorText(error: AvatarError?): String =
    when (error) {
        null -> ""
        AvatarError.Camera -> stringResource(Res.string.avatar_error_camera)
        AvatarError.ImageProcess -> stringResource(Res.string.avatar_error_image_process)
        AvatarError.Save -> stringResource(Res.string.avatar_error_save)
        AvatarError.TooLarge -> stringResource(Res.string.avatar_error_too_large)
        AvatarError.SourceTooLarge -> stringResource(Res.string.avatar_error_source_too_large)
        AvatarError.UnsupportedType -> stringResource(Res.string.avatar_error_unsupported_type)
        AvatarError.ImageLoad -> stringResource(Res.string.avatar_error_image_load)
        is AvatarError.Failed -> failureMessageText(error.failure)
    }

private val UserProfile.displayName: String
    get() = nickname?.takeIf { it.isNotBlank() } ?: username
