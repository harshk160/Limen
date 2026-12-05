package io.github.harshk160.limen.presentation.screens.buyerlogin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.harshk160.limen.designsystem.components.AppCardContainer
import io.github.harshk160.limen.designsystem.components.Divider
import io.github.harshk160.limen.designsystem.components.LimenDefaults
import io.github.harshk160.limen.designsystem.components.LimenPrimaryButton
import io.github.harshk160.limen.designsystem.theme.AppTheme
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.btn_hide
import io.github.harshk160.limen.generated.resources.btn_show
import io.github.harshk160.limen.generated.resources.buyer_login_error_network_hint
import io.github.harshk160.limen.generated.resources.buyer_login_error_not_buyer
import io.github.harshk160.limen.generated.resources.buyer_login_footer_demo_accounts
import io.github.harshk160.limen.generated.resources.buyer_login_subtitle
import io.github.harshk160.limen.generated.resources.buyer_login_title
import io.github.harshk160.limen.generated.resources.login_error_network_hosted
import io.github.harshk160.limen.generated.resources.login_waking_up_server
import io.github.harshk160.limen.generated.resources.shop_login_email_label
import io.github.harshk160.limen.generated.resources.shop_login_error_blank_credentials
import io.github.harshk160.limen.generated.resources.shop_login_error_session_expired
import io.github.harshk160.limen.generated.resources.shop_login_password_label
import io.github.harshk160.limen.generated.resources.shop_login_server_apply
import io.github.harshk160.limen.generated.resources.shop_login_server_saved
import io.github.harshk160.limen.generated.resources.shop_login_server_section
import io.github.harshk160.limen.generated.resources.shop_login_server_url_label
import io.github.harshk160.limen.generated.resources.shop_login_sign_in
import io.github.harshk160.limen.generated.resources.shop_login_signing_in
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuyerLoginScreen(
    viewModel: BuyerLoginViewModel,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isAuthenticated) {
        if (uiState.isAuthenticated) {
            viewModel.onNavigationHandled()
            onLoginSuccess()
        }
    }

    BuyerLoginScreen(
        uiState = uiState,
        onUiEvent = viewModel::onUiEvent,
        modifier = modifier,
    )
}

@Composable
fun BuyerLoginScreen(
    uiState: BuyerLoginUiState,
    onUiEvent: (BuyerLoginUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val textFieldColors = LimenDefaults.textFieldColors()
    val submitOnEnterModifier =
        Modifier.onPreviewKeyEvent { keyEvent ->
            if (
                keyEvent.type == KeyEventType.KeyDown &&
                (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                !uiState.isLoading
            ) {
                onUiEvent(BuyerLoginUiEvent.Submit)
                true
            } else {
                false
            }
        }

    Box(
        modifier =
        modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .systemBarsPadding()
            .padding(AppTheme.spacing.outerSpacing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sectionSpacing),
        ) {
            AppCardContainer(
                modifier = Modifier.fillMaxWidth(),
                shape = AppTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(Res.string.buyer_login_title),
                            style = AppTheme.typography.h1,
                            color = AppTheme.colors.text.primary,
                        )
                        Text(
                            text = stringResource(Res.string.buyer_login_subtitle),
                            style = AppTheme.typography.bodyMedium,
                            color = AppTheme.colors.text.secondary,
                        )
                    }

                    uiState.error?.let { error ->
                        BuyerLoginErrorBanner(text = resolveBuyerLoginErrorText(error))
                    }

                    OutlinedTextField(
                        value = uiState.email,
                        onValueChange = { onUiEvent(BuyerLoginUiEvent.EmailChanged(it)) },
                        label = { Text(stringResource(Res.string.shop_login_email_label)) },
                        singleLine = true,
                        enabled = !uiState.isLoading,
                        shape = AppTheme.shapes.medium,
                        colors = textFieldColors,
                        keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth().then(submitOnEnterModifier),
                    )

                    OutlinedTextField(
                        value = uiState.password,
                        onValueChange = { onUiEvent(BuyerLoginUiEvent.PasswordChanged(it)) },
                        label = { Text(stringResource(Res.string.shop_login_password_label)) },
                        singleLine = true,
                        enabled = !uiState.isLoading,
                        shape = AppTheme.shapes.medium,
                        colors = textFieldColors,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (!uiState.isLoading) {
                                    focusManager.clearFocus()
                                    onUiEvent(BuyerLoginUiEvent.Submit)
                                }
                            },
                        ),
                        modifier = Modifier.fillMaxWidth().then(submitOnEnterModifier),
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LimenPrimaryButton(
                            onClick = {
                                focusManager.clearFocus()
                                onUiEvent(BuyerLoginUiEvent.Submit)
                            },
                            enabled = !uiState.isLoading,
                            shape = AppTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = AppTheme.colors.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(Res.string.shop_login_signing_in),
                                    style = AppTheme.typography.button,
                                )
                            } else {
                                Text(
                                    text = stringResource(Res.string.shop_login_sign_in),
                                    style = AppTheme.typography.button,
                                )
                            }
                        }

                        AnimatedVisibility(visible = uiState.isLoading && uiState.showWakingUpMessage) {
                            Text(
                                text = stringResource(Res.string.login_waking_up_server),
                                style = AppTheme.typography.bodySmall,
                                color = AppTheme.colors.text.secondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Divider()

                    BuyerServerEndpointSection(
                        uiState = uiState,
                        onUiEvent = onUiEvent,
                    )
                }
            }

            Text(
                text = stringResource(Res.string.buyer_login_footer_demo_accounts),
                style = AppTheme.typography.bodySmall,
                color = AppTheme.colors.text.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BuyerLoginErrorBanner(text: String) {
    val errorPair = AppTheme.statusColors.error
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = AppTheme.shapes.medium,
        color = errorPair.container,
        border = BorderStroke(1.dp, AppTheme.colors.outline),
    ) {
        Text(
            text = text,
            style = AppTheme.typography.bodyMedium,
            color = errorPair.content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun BuyerServerEndpointSection(
    uiState: BuyerLoginUiState,
    onUiEvent: (BuyerLoginUiEvent) -> Unit,
) {
    val textFieldColors = LimenDefaults.textFieldColors()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.shop_login_server_section),
                style = AppTheme.typography.subheading,
                color = AppTheme.colors.text.primary,
            )
            TextButton(
                onClick = { onUiEvent(BuyerLoginUiEvent.ToggleServerSection) },
                enabled = !uiState.isLoading,
                colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
            ) {
                Text(
                    text =
                    stringResource(
                        if (uiState.isServerSectionExpanded) Res.string.btn_hide else Res.string.btn_show,
                    ),
                    style = AppTheme.typography.button,
                )
            }
        }

        AnimatedVisibility(visible = uiState.isServerSectionExpanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.serverUrl,
                    onValueChange = { onUiEvent(BuyerLoginUiEvent.ServerUrlChanged(it)) },
                    label = { Text(stringResource(Res.string.shop_login_server_url_label)) },
                    singleLine = true,
                    enabled = !uiState.isLoading,
                    isError = uiState.serverUrlError != null,
                    shape = AppTheme.shapes.medium,
                    colors = textFieldColors,
                    supportingText = {
                        when {
                            uiState.serverUrlError != null -> {
                                Text(
                                    text = uiState.serverUrlError,
                                    color = AppTheme.colors.status.error,
                                )
                            }

                            uiState.isServerUrlSaved -> {
                                Text(
                                    text = stringResource(Res.string.shop_login_server_saved),
                                    color = AppTheme.colors.text.secondary,
                                )
                            }
                        }
                    },
                    keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions =
                    KeyboardActions(
                        onDone = { onUiEvent(BuyerLoginUiEvent.ApplyServerUrl) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { onUiEvent(BuyerLoginUiEvent.ApplyServerUrl) },
                        enabled = !uiState.isLoading,
                        colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colors.primary),
                    ) {
                        Text(
                            text = stringResource(Res.string.shop_login_server_apply),
                            style = AppTheme.typography.button,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun resolveBuyerLoginErrorText(error: BuyerLoginError): String = when (error) {
    BuyerLoginError.BlankCredentials -> stringResource(Res.string.shop_login_error_blank_credentials)

    BuyerLoginError.BuyerRoleRequired -> stringResource(Res.string.buyer_login_error_not_buyer)

    BuyerLoginError.SessionExpired -> stringResource(Res.string.shop_login_error_session_expired)

    is BuyerLoginError.NetworkUnreachable ->
        if (error.hosted) {
            stringResource(Res.string.login_error_network_hosted)
        } else {
            stringResource(Res.string.buyer_login_error_network_hint, error.serverUrl)
        }

    is BuyerLoginError.ServerMessage -> error.message
}

@Preview
@Composable
private fun BuyerLoginScreenPreview() {
    AppTheme {
        BuyerLoginScreen(
            uiState =
            BuyerLoginUiState(
                serverUrl = "http://10.0.2.2:8080",
                isServerSectionExpanded = true,
            ),
            onUiEvent = {},
        )
    }
}
