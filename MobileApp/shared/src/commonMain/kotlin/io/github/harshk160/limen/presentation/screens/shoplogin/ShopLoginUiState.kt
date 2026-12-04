package io.github.harshk160.limen.presentation.screens.shoplogin

sealed interface ShopLoginError {
    data object BlankCredentials : ShopLoginError
    data object SellerRoleRequired : ShopLoginError
    data object SessionExpired : ShopLoginError
    data class NetworkUnreachable(val serverUrl: String, val hosted: Boolean) : ShopLoginError
    data class ServerMessage(val message: String) : ShopLoginError
}

data class ShopLoginUiState(
    val email: String = "",
    val password: String = "",
    val serverUrl: String = "",
    val isServerSectionExpanded: Boolean = false,
    val serverUrlError: String? = null,
    val isServerUrlSaved: Boolean = false,
    val isLoading: Boolean = false,
    val showWakingUpMessage: Boolean = false,
    val error: ShopLoginError? = null,
    val isAuthenticated: Boolean = false,
) {
    override fun toString(): String = "ShopLoginUiState(email=$email, password=<redacted>, serverUrl=$serverUrl, " +
        "isServerSectionExpanded=$isServerSectionExpanded, serverUrlError=$serverUrlError, " +
        "isServerUrlSaved=$isServerUrlSaved, isLoading=$isLoading, " +
        "showWakingUpMessage=$showWakingUpMessage, error=$error, isAuthenticated=$isAuthenticated)"
}

sealed interface ShopLoginUiEvent {
    data class EmailChanged(val email: String) : ShopLoginUiEvent
    data class PasswordChanged(val password: String) : ShopLoginUiEvent
    data object ToggleServerSection : ShopLoginUiEvent
    data class ServerUrlChanged(val url: String) : ShopLoginUiEvent
    data object ApplyServerUrl : ShopLoginUiEvent
    data object Submit : ShopLoginUiEvent
}
