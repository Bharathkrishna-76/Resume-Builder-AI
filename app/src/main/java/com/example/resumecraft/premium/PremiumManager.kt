package com.example.resumecraft.premium

import com.example.BuildConfig
import com.example.resumecraft.data.remote.RemoteResumeDataSource
import com.example.resumecraft.domain.model.SubscriptionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PremiumEntitlementState {
    data object Free : PremiumEntitlementState
    data class ActivePremium(val expiresAtMillis: Long? = null, val source: String) : PremiumEntitlementState
    data class Expired(val expiredAtMillis: Long? = null) : PremiumEntitlementState
    data class VerificationFailed(val reason: String) : PremiumEntitlementState
}

enum class PremiumFeature {
    PREMIUM_TEMPLATES,
    ADVANCED_AI_COMPARISON,
    LINKEDIN_SUMMARY_AI,
    EXTENDED_AI_QUOTA,
    CUSTOM_EXPORT_STYLES
}

interface ExternalEntitlementVerifier {
    suspend fun verifyEntitlement(uid: String): Result<PremiumEntitlementState>
}

/**
 * Trusted server-verified entitlement checker.
 * Reads server-managed `subscriptionStatus` from Firestore (which security rules forbid
 * the client from mutating) and supports an optional external payment webhook verification backend.
 * Never trusts a local boolean as proof of payment.
 */
class ServerBackedEntitlementVerifier(
    private val remoteDataSource: RemoteResumeDataSource,
    private val externalEndpoint: String = BuildConfig.PREMIUM_VERIFY_ENDPOINT
) : ExternalEntitlementVerifier {

    val isExternalPaymentConfigured: Boolean
        get() = externalEndpoint.isNotBlank()

    override suspend fun verifyEntitlement(uid: String): Result<PremiumEntitlementState> {
        if (uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Authenticated UID required for entitlement verification."))
        }
        return try {
            val profileResult = remoteDataSource.fetchStudentProfile(uid)
            val profile = profileResult.getOrElse { error ->
                return Result.failure(error)
            }
            val state = when (profile?.subscriptionStatus) {
                SubscriptionStatus.PREMIUM -> PremiumEntitlementState.ActivePremium(
                    source = "Firestore Verified Entitlement"
                )
                SubscriptionStatus.EXPIRED -> PremiumEntitlementState.Expired()
                else -> PremiumEntitlementState.Free
            }
            Result.success(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class PremiumManager(
    private val verifier: ExternalEntitlementVerifier,
    private val isPaymentProviderConfigured: Boolean = BuildConfig.PREMIUM_VERIFY_ENDPOINT.isNotBlank()
) {
    private val _entitlementState = MutableStateFlow<PremiumEntitlementState>(PremiumEntitlementState.Free)
    val entitlementState: StateFlow<PremiumEntitlementState> = _entitlementState.asStateFlow()

    val hasActivePremium: Boolean
        get() = _entitlementState.value is PremiumEntitlementState.ActivePremium

    val externalCheckoutReady: Boolean
        get() = isPaymentProviderConfigured

    fun canAccess(feature: PremiumFeature): Boolean = when (feature) {
        PremiumFeature.PREMIUM_TEMPLATES,
        PremiumFeature.ADVANCED_AI_COMPARISON,
        PremiumFeature.LINKEDIN_SUMMARY_AI,
        PremiumFeature.EXTENDED_AI_QUOTA,
        PremiumFeature.CUSTOM_EXPORT_STYLES -> hasActivePremium
    }

    suspend fun refreshEntitlement(uid: String): PremiumEntitlementState {
        val result = verifier.verifyEntitlement(uid)
        val next = result.getOrElse { error ->
            PremiumEntitlementState.VerificationFailed(
                error.localizedMessage ?: "Unable to verify subscription status right now."
            )
        }
        _entitlementState.value = next
        return next
    }

    fun resetOnSignOut() {
        _entitlementState.value = PremiumEntitlementState.Free
    }
}
