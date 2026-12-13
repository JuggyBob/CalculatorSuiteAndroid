package com.calcsuite.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.calcsuite.core.CalcResult
import com.calcsuite.core.EngineErrorKeysFinance
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.err
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL

/** Immutable snapshot of exchange rates relative to [base]. */
data class RatesSnapshot(
    val base: String,
    val rates: Map<String, BigDecimal>,
    /** When this device fetched the snapshot. */
    val fetchedAtMillis: Long,
    /** Provider's own "last update" timestamp, when reported. */
    val providerUpdatedAtMillis: Long,
    val sourceLabel: String,
) {
    fun rateFor(code: String): BigDecimal? =
        if (code == base) BigDecimal.ONE else rates[code]

    fun isStale(nowMillis: Long = System.currentTimeMillis(), maxAgeMillis: Long = STALE_AFTER_MS): Boolean =
        nowMillis - fetchedAtMillis > maxAgeMillis

    companion object {
        /** Rates are refreshed daily by the provider; warn after 24 h. */
        const val STALE_AFTER_MS = 24L * 60 * 60 * 1000
    }
}

/**
 * Parses the JSON document returned by open.er-api.com.
 *
 * ```
 * {"result":"success","time_last_update_unix":1699999999,"base_code":"USD",
 *  "rates":{"EUR":0.92, "GBP":0.79, ...}}
 * ```
 * Pure function so that it can be unit-tested without a network connection.
 */
object RateParser {
    const val SOURCE_LABEL = "open.er-api.com (reference rates)"

    fun parse(json: String, fetchedAtMillis: Long): CalcResult<RatesSnapshot> {
        return try {
            val root = JSONObject(json)
            val status = root.optString("result", "success")
            if (status != "success") {
                // The provider's own reason is external text: keep it verbatim. Only
                // the locally supplied default is a known, localizable condition.
                val message = root.optString("error-type", "Rate provider reported an error")
                return if (message == "Rate provider reported an error") {
                    errLocalized(
                        ErrorKind.Unavailable,
                        message,
                        EngineErrorKeysFinance.RATES_PROVIDER_ERROR,
                    )
                } else {
                    err(ErrorKind.Unavailable, message)
                }
            }
            val rawBase = root.optString("base_code", root.optString("base", "USD"))
            val base = if (RateLimits.isValidCurrencyCode(rawBase)) rawBase else "USD"
            val ratesObject = root.optJSONObject("rates")
                ?: return errLocalized(
                    ErrorKind.Unavailable,
                    "Rate data was missing from the provider response",
                    EngineErrorKeysFinance.RATES_DATA_MISSING,
                )
            val rates = HashMap<String, BigDecimal>(minOf(ratesObject.length(), RateLimits.MAX_RATES))
            val keys = ratesObject.keys()
            while (keys.hasNext() && rates.size < RateLimits.MAX_RATES) {
                val code = keys.next()
                if (!RateLimits.isValidCurrencyCode(code)) continue
                val raw = ratesObject.optDouble(code, Double.NaN)
                if (raw.isFinite() && raw > 0.0) {
                    rates[code] = BigDecimal.valueOf(raw)
                }
            }
            if (rates.isEmpty()) {
                return errLocalized(
                    ErrorKind.Unavailable,
                    "The provider returned no usable rates",
                    EngineErrorKeysFinance.RATES_NO_USABLE_RATES,
                )
            }
            val fetchedSeconds = RateLimits.saneFetchedSeconds(fetchedAtMillis)
            val rawUpdate = root.optLong("time_last_update_unix", fetchedSeconds)
            val lastUpdate = RateLimits.saneProviderSeconds(rawUpdate, fetchedAtMillis) * 1000L
            ok(
                RatesSnapshot(
                    base = base,
                    rates = rates,
                    fetchedAtMillis = fetchedSeconds * 1000L,
                    providerUpdatedAtMillis = lastUpdate,
                    sourceLabel = SOURCE_LABEL,
                ),
            )
        } catch (_: StackOverflowError) {
            errLocalized(
                ErrorKind.Unavailable,
                "The exchange-rate data could not be read",
                EngineErrorKeysFinance.RATES_UNREADABLE,
            )
        } catch (_: Exception) {
            errLocalized(
                ErrorKind.Unavailable,
                "The exchange-rate data could not be read",
                EngineErrorKeysFinance.RATES_UNREADABLE,
            )
        }
    }

    /**
     * Converts [amount] between two currencies using a single base-relative
     * snapshot. Cross rates are derived as rate(to) / rate(from).
     */
    fun convert(
        amount: BigDecimal,
        from: String,
        to: String,
        snapshot: RatesSnapshot,
    ): CalcResult<BigDecimal> {
        val fromRate = snapshot.rateFor(from)
            ?: return errLocalized(
                ErrorKind.InvalidInput,
                "No rate available for $from",
                EngineErrorKeysFinance.RATES_NO_RATE,
                from,
            )
        val toRate = snapshot.rateFor(to)
            ?: return errLocalized(
                ErrorKind.InvalidInput,
                "No rate available for $to",
                EngineErrorKeysFinance.RATES_NO_RATE,
                to,
            )
        if (fromRate.signum() == 0) {
            return errLocalized(
                ErrorKind.DivisionByZero,
                "The rate for $from is zero",
                EngineErrorKeysFinance.RATES_RATE_ZERO,
                from,
            )
        }
        val value = amount.multiply(toRate, MathContext(20, RoundingMode.HALF_UP))
            .divide(fromRate, MathContext(20, RoundingMode.HALF_UP))
        return ok(value)
    }

    /** The pair rate `from → to` for display. */
    fun pairRate(from: String, to: String, snapshot: RatesSnapshot): CalcResult<BigDecimal> =
        convert(BigDecimal.ONE, from, to, snapshot)
}

/**
 * Loads exchange rates from open.er-api.com, a free, key-less reference-rate
 * service that publishes daily ECB-style rates, and keeps the last successful
 * response in DataStore so the converter works offline.
 */
class CurrencyRepository internal constructor(private val store: DataStore<Preferences>) {

    constructor(context: Context) : this(context.appDataStore)

    /** Cached snapshot, or null when the app has never fetched successfully. */
    val cached: Flow<RatesSnapshot?> = store.data.map { prefs ->
        val json = prefs[KEY_RATES_JSON] ?: return@map null
        if (json.length > RateLimits.MAX_RESPONSE_CHARS) return@map null
        val fetchedAt = prefs[KEY_RATES_FETCHED] ?: 0L
        RateParser.parse(json, fetchedAt).valueOrNull()
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(null)
    }

    /** Fetches fresh rates and stores them on success. */
    suspend fun refresh(base: String = "USD"): CalcResult<RatesSnapshot> = withContext(Dispatchers.IO) {
        if (!RateLimits.isValidCurrencyCode(base)) {
            errLocalized<RatesSnapshot>(
                ErrorKind.InvalidInput,
                RateLimits.INVALID_CODE_MESSAGE,
                EngineErrorKeysFinance.RATES_INVALID_CODE,
            )
        } else {
            val result = fetchRates(base)
            if (result is CalcResult.Ok) storeSnapshot(result.value) else result
        }
    }

    /**
     * Stores a fetched snapshot. A storage failure is reported as an error
     * result instead of escaping; cancellation always propagates.
     */
    internal suspend fun storeSnapshot(snapshot: RatesSnapshot): CalcResult<RatesSnapshot> = try {
        store.edit { prefs ->
            prefs[KEY_RATES_JSON] = snapshot.toJson()
            prefs[KEY_RATES_FETCHED] = snapshot.fetchedAtMillis
            prefs[KEY_RATES_BASE] = snapshot.base
        }
        ok(snapshot)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        err(ErrorKind.Unavailable, "The exchange rates could not be saved")
    }

    private fun RatesSnapshot.toJson(): String {
        val ratesObject = JSONObject()
        rates.forEach { (code, value) -> ratesObject.put(code, value.toDouble()) }
        return JSONObject().apply {
            put("result", "success")
            put("base_code", base)
            put("time_last_update_unix", providerUpdatedAtMillis / 1000L)
            put("rates", ratesObject)
        }.toString()
    }

    private suspend fun fetchRates(base: String): CalcResult<RatesSnapshot> {
        // Only a plain three-letter code may reach the URL: anything else is
        // rejected before a request is built.
        if (!RateLimits.isValidCurrencyCode(base)) {
            return errLocalized(
                ErrorKind.InvalidInput,
                RateLimits.INVALID_CODE_MESSAGE,
                EngineErrorKeysFinance.RATES_INVALID_CODE,
            )
        }
        val url = URL("https://open.er-api.com/v6/latest/$base")
        var connection: HttpURLConnection? = null
        var onCompletion: kotlinx.coroutines.DisposableHandle? = null
        val context = currentCoroutineContext()
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "CalcSuite/1.0 (Android)")
            }
            context.ensureActive()
            // A cancelled screen must not leave the HTTP request waiting for
            // its socket timeout: disconnect from the job's completion.
            onCompletion = context[Job]?.invokeOnCompletion {
                connection?.disconnect()
            }
            val code = connection.responseCode
            if (code != 200) {
                return errLocalized(
                    ErrorKind.Unavailable,
                    "Exchange-rate service returned HTTP $code",
                    EngineErrorKeysFinance.RATES_HTTP_ERROR,
                    code,
                )
            }
            val body = connection.inputStream.bufferedReader().use { reader ->
                RateLimits.readTextCapped(reader, RateLimits.MAX_RESPONSE_CHARS) {
                    !context.isActive
                }
            }
            context.ensureActive()
            RateParser.parse(body, System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            errLocalized(
                ErrorKind.Unavailable,
                "No internet connection",
                EngineErrorKeysFinance.RATES_NO_INTERNET,
            )
        } catch (e: java.net.SocketTimeoutException) {
            errLocalized(
                ErrorKind.Unavailable,
                "The exchange-rate service timed out",
                EngineErrorKeysFinance.RATES_TIMEOUT,
            )
        } catch (e: Exception) {
            errLocalized(
                ErrorKind.Unavailable,
                "Could not reach the exchange-rate service",
                EngineErrorKeysFinance.RATES_UNREACHABLE,
            )
        } finally {
            onCompletion?.dispose()
            connection?.disconnect()
        }
    }

    private companion object {
        val KEY_RATES_JSON = stringPreferencesKey("rates_json")
        val KEY_RATES_FETCHED = longPreferencesKey("rates_fetched_at")
        val KEY_RATES_BASE = stringPreferencesKey("rates_base")
    }
}
