package io.github.harshk160.limen.presentation.screens.buyerlogin

sealed interface BuyerLoginError {
    data object BlankCredentials : BuyerLoginError
    data object BuyerRoleRequired : BuyerLoginError
    data object SessionExpired : BuyerLoginError
    data class NetworkUnreachable(val serverUrl: String, val hosted: Boolean) : BuyerLoginError
    data class ServerMessage(val message: String) : BuyerLoginError
}

data class BuyerLoginUiState(
    val email: String = "",
    val password: String = "",
    val serverUrl: String = "",
    val isServerSectionExpanded: Boolean = false,
    val serverUrlError: String? = null,
    val isServerUrlSaved: Boolean = false,
    val isLoading: Boolean = false,
    val showWakingUpMessage: Boolean = false,
    val error: BuyerLoginError? = null,
    val isAuthenticated: Boolean = false,
) {
    override fun toString(): String = "BuyerLoginUiState(email=$email, password=<redacted>, serverUrl=$serverUrl, " +
        "isServerSectionExpanded=$isServerSectionExpanded, serverUrlError=$serverUrlError, " +
        "isServerUrlSaved=$isServerUrlSaved, isLoading=$isLoading, " +
        "showWakingUpMessage=$showWakingUpMessage, error=$error, isAuthenticated=$isAuthenticated)"
}

sealed interface BuyerLoginUiEvent {
    data class EmailChanged(val email: String) : BuyerLoginUiEvent
    data class PasswordChanged(val password: String) : BuyerLoginUiEvent
    data object ToggleServerSection : BuyerLoginUiEvent
    data class ServerUrlChanged(val url: String) : BuyerLoginUiEvent
    data object ApplyServerUrl : BuyerLoginUiEvent
    data object Submit : BuyerLoginUiEvent
}
