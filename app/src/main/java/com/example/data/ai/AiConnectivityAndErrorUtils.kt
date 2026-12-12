package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class OfflineAiException(message: String) : IOException(message)

object AiConnectivityAndErrorUtils {

    fun isNetworkConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }.getOrDefault(true)
    }

    fun ensureOnlineOrThrow(context: Context) {
        if (!isNetworkConnected(context)) {
            throw OfflineAiException(
                "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી (Offline). AI પ્રક્રિયા માટે કૃપા કરીને Wi-Fi અથવા Mobile Data ચાલુ કરો."
            )
        }
    }

    fun formatFriendlyAiError(throwable: Throwable): String {
        if (throwable is OfflineAiException) {
            return throwable.message ?: "ઇન્ટરનેટ કનેક્શન ઉપલબ્ધ નથી."
        }
        val raw = throwable.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            throwable is TimeoutCancellationException ||
                throwable is RequestTimeoutException ||
                throwable is SocketTimeoutException ||
                "timeout" in lower ||
                "deadline exceeded" in lower ->
                "AI સર્વર તરફથી સમયમર્યાદા પૂરી થઈ ગઈ (Timeout). કૃપા કરીને ઓછા પેજ પસંદ કરીને ફરી પ્રયાસ કરો."

            throwable is QuotaExceededException ||
                "429" in lower ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "too many requests" in lower ||
                "rate limit" in lower ->
                "AI સેવા પર હાલ વધુ ટ્રાફિક / પ્રદાતાની દૈનિક લિમિટ આવી ગઈ છે (Provider Rate/Quota Limit). થોડા સમય પછી ફરી પ્રયાસ કરો."

            "app check" in lower ||
                Regex("\\b403\\b").containsMatchIn(lower) ||
                "permission_denied" in lower ->
                "Firebase App Check અથવા API ચકાસણી નિષ્ફળ ગઈ (HTTP 403). કૃપા કરીને એપનું Play Store/Release અથવા Debug કન્ફિગરેશન તપાસો."

            throwable is UnknownHostException ||
                throwable is ConnectException ||
                "unable to resolve host" in lower ||
                "network" in lower && throwable is IOException ->
                "નેટવર્ક અથવા ઇન્ટરનેટ કનેક્શનની સમસ્યા છે. કૃપા કરીને ઇન્ટરનેટ તપાસી ફરી પ્રયાસ કરો."

            throwable is ResponseStoppedException ->
                "જવાબ ખૂબ લાંબો હોવાથી અધવચ્ચે અટક્યો. ઓછા પ્રશ્નો/પૃષ્ઠો પસંદ કરી ફરી પ્રયાસ કરો."

            throwable is ServerException && ("503" in lower || "overloaded" in lower || "unavailable" in lower) ->
                "AI સર્વર હાલ વ્યસ્ત છે (503). થોડી સેકંડ પછી ફરી પ્રયાસ કરો."

            raw.isNotBlank() -> raw
            else -> "AI પ્રક્રિયા દરમિયાન અજાણી ભૂલ આવી. કૃપા કરીને ફરી પ્રયાસ કરો."
        }
    }
}
