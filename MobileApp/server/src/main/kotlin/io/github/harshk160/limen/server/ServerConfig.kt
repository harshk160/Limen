package io.github.harshk160.limen.server

import io.github.harshk160.limen.core.domain.TimeoutPolicy
import org.slf4j.LoggerFactory
import java.security.SecureRandom
import java.util.Base64

data class ServerConfig(
    val port: Int = DEFAULT_PORT,
    val jwtSecret: String,
    val jwtIssuer: String = DEFAULT_JWT_ISSUER,
    val jwtAudience: String = DEFAULT_JWT_AUDIENCE,
    val tokenTtlMillis: Long = DEFAULT_TOKEN_TTL_MINUTES * MILLIS_PER_MINUTE,
    val passwordIterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    val demoPassword: String = DEFAULT_DEMO_PASSWORD,
    val timeoutPolicy: TimeoutPolicy = TimeoutPolicy(),
    val expiryJobIntervalMillis: Long = DEFAULT_EXPIRY_JOB_INTERVAL_MILLIS,
    val platformUpiId: String = DEFAULT_PLATFORM_UPI_ID,
    val platformPayeeName: String = DEFAULT_PLATFORM_PAYEE_NAME,
    val simulatedVerificationEnabled: Boolean = DEFAULT_SIMULATED_VERIFICATION_ENABLED,
) {
    init {
        require(port in 1..65535) { "port must be in 1..65535, got $port" }
        require(jwtSecret.isNotBlank()) { "jwtSecret must not be blank" }
        require(jwtSecret.length >= MIN_JWT_SECRET_LENGTH) {
            "jwtSecret must be at least $MIN_JWT_SECRET_LENGTH characters, got ${jwtSecret.length}"
        }
        require(jwtIssuer.isNotBlank()) { "jwtIssuer must not be blank" }
        require(jwtAudience.isNotBlank()) { "jwtAudience must not be blank" }
        require(tokenTtlMillis > 0L) { "tokenTtlMillis must be positive" }
        require(passwordIterations > 0) { "passwordIterations must be positive" }
        require(demoPassword.isNotBlank()) { "demoPassword must not be blank" }
        require(platformUpiId.isNotBlank()) { "platformUpiId must not be blank" }
        require(platformPayeeName.isNotBlank()) { "platformPayeeName must not be blank" }
    }

    override fun toString(): String = "ServerConfig(port=$port, jwtSecret=<redacted>, jwtIssuer=$jwtIssuer, " +
        "jwtAudience=$jwtAudience, tokenTtlMillis=$tokenTtlMillis, " +
        "passwordIterations=$passwordIterations, demoPassword=<redacted>, " +
        "timeoutPolicy=$timeoutPolicy, expiryJobIntervalMillis=$expiryJobIntervalMillis, " +
        "platformUpiId=$platformUpiId, platformPayeeName=$platformPayeeName, " +
        "simulatedVerificationEnabled=$simulatedVerificationEnabled)"

    companion object {
        private val logger = LoggerFactory.getLogger(ServerConfig::class.java)
        private val secureRandom = SecureRandom()

        const val MIN_JWT_SECRET_LENGTH: Int = 32
        const val DEFAULT_PORT: Int = 8080
        const val DEFAULT_JWT_ISSUER: String = "limen"
        const val DEFAULT_JWT_AUDIENCE: String = "limen-clients"
        const val DEFAULT_TOKEN_TTL_MINUTES: Long = 720L
        const val DEFAULT_PBKDF2_ITERATIONS: Int = 600_000
        const val DEFAULT_DEMO_PASSWORD: String = "limen-demo-1234"
        const val DEFAULT_APPROVAL_WINDOW_SECONDS: Long = 180L
        const val DEFAULT_PAYMENT_WINDOW_SECONDS: Long = 300L
        const val DEFAULT_EXPIRY_JOB_INTERVAL_MILLIS: Long = 5_000L
        const val DEFAULT_PLATFORM_UPI_ID: String = "demo@upi"
        const val DEFAULT_PLATFORM_PAYEE_NAME: String = "Limen"
        const val DEFAULT_SIMULATED_VERIFICATION_ENABLED: Boolean = true

        private const val MILLIS_PER_SECOND: Long = 1_000L
        private const val MILLIS_PER_MINUTE: Long = 60_000L
        private const val GENERATED_SECRET_BYTES: Int = 32

        fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            val port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT
            val jwtSecret =
                env["LIMEN_JWT_SECRET"]?.takeIf { it.isNotBlank() } ?: run {
                    logger.warn(
                        "LIMEN_JWT_SECRET is not set; generating a 32-byte ephemeral signing secret. " +
                            "Issued tokens will not survive a server restart.",
                    )
                    val bytes = ByteArray(GENERATED_SECRET_BYTES)
                    secureRandom.nextBytes(bytes)
                    Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
                }
            val tokenTtlMinutes = env["LIMEN_TOKEN_TTL_MINUTES"]?.toLongOrNull() ?: DEFAULT_TOKEN_TTL_MINUTES
            val passwordIterations = env["LIMEN_PBKDF2_ITERATIONS"]?.toIntOrNull() ?: DEFAULT_PBKDF2_ITERATIONS
            val demoPassword = env["LIMEN_DEMO_PASSWORD"]?.takeIf { it.isNotBlank() } ?: DEFAULT_DEMO_PASSWORD
            val approvalSeconds =
                env["LIMEN_APPROVAL_WINDOW_SECONDS"]?.toLongOrNull() ?: DEFAULT_APPROVAL_WINDOW_SECONDS
            val paymentSeconds =
                env["LIMEN_PAYMENT_WINDOW_SECONDS"]?.toLongOrNull() ?: DEFAULT_PAYMENT_WINDOW_SECONDS
            val expiryJobIntervalMillis =
                env["LIMEN_EXPIRY_JOB_INTERVAL_MILLIS"]?.toLongOrNull() ?: DEFAULT_EXPIRY_JOB_INTERVAL_MILLIS
            val platformUpiId = env["LIMEN_PLATFORM_UPI_ID"]?.takeIf { it.isNotBlank() } ?: DEFAULT_PLATFORM_UPI_ID
            val platformPayeeName =
                env["LIMEN_PLATFORM_UPI_NAME"]?.takeIf { it.isNotBlank() } ?: DEFAULT_PLATFORM_PAYEE_NAME
            val simulatedVerificationEnabled =
                env["LIMEN_SIMULATED_VERIFICATION"]
                    ?.trim()
                    ?.lowercase()
                    ?.toBooleanStrictOrNull()
                    ?: DEFAULT_SIMULATED_VERIFICATION_ENABLED

            return ServerConfig(
                port = port,
                jwtSecret = jwtSecret,
                tokenTtlMillis = tokenTtlMinutes * MILLIS_PER_MINUTE,
                passwordIterations = passwordIterations,
                demoPassword = demoPassword,
                timeoutPolicy =
                TimeoutPolicy(
                    approvalWindowMillis = approvalSeconds * MILLIS_PER_SECOND,
                    paymentWindowMillis = paymentSeconds * MILLIS_PER_SECOND,
                ),
                expiryJobIntervalMillis = expiryJobIntervalMillis,
                platformUpiId = platformUpiId,
                platformPayeeName = platformPayeeName,
                simulatedVerificationEnabled = simulatedVerificationEnabled,
            )
        }
    }
}
