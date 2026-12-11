package com.aizram.launcher.auth

import com.aizram.launcher.BuildConfig
import com.aizram.launcher.model.MinecraftAccount
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Official Microsoft OAuth 2.0 Device Code -> Xbox Live -> XSTS -> Minecraft Services flow.
 * Note: Replace CLIENT_ID with your registered Azure AD public client ID for production use.
 */
object MicrosoftAuthManager {
    // Set AZURE_CLIENT_ID in gradle.properties or as a CI secret. Must be an Azure app approved by Mojang.
    private val CLIENT_ID: String = BuildConfig.AZURE_CLIENT_ID
    private const val SCOPE = "XboxLive.signin offline_access"

    data class DeviceCodePrompt(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val intervalSeconds: Int,
        val expiresInSeconds: Int
    )

    fun requestDeviceCode(): DeviceCodePrompt {
        val body = "client_id=${enc(CLIENT_ID)}&scope=${enc(SCOPE)}"
        val json = postForm(
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
            body
        )
        return DeviceCodePrompt(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUri = json.getString("verification_uri"),
            intervalSeconds = json.optInt("interval", 5),
            expiresInSeconds = json.optInt("expires_in", 900)
        )
    }

    fun pollDeviceToken(prompt: DeviceCodePrompt): MinecraftAccount {
        val deadline = System.currentTimeMillis() + prompt.expiresInSeconds * 1000L
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(prompt.intervalSeconds * 1000L)
            val body = "grant_type=${enc("urn:ietf:params:oauth:grant-type:device_code")}" +
                "&client_id=${enc(CLIENT_ID)}&device_code=${enc(prompt.deviceCode)}"
            val resp = postFormRaw(
                "https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
                body
            )
            if (resp.has("access_token")) {
                val msToken = resp.getString("access_token")
                return completeMinecraftLogin(msToken)
            }
            val err = resp.optString("error", "")
            if (err != "authorization_pending" && err != "slow_down") {
                throw IllegalStateException("Microsoft OAuth failed: $err")
            }
        }
        throw IllegalStateException("Device code expired before sign-in completed.")
    }

    private fun completeMinecraftLogin(msAccessToken: String): MinecraftAccount {
        // 1. Xbox Live User Authenticate
        val xblReq = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", "d=$msAccessToken")
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }
        val xblResp = postJson("https://user.auth.xboxlive.com/user/authenticate", xblReq)
        val xblToken = xblResp.getString("Token")
        val uhs = xblResp.getJSONObject("DisplayClaims")
            .getJSONArray("xui").getJSONObject(0).getString("uhs")

        // 2. XSTS Authorize
        val xstsReq = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("SandboxId", "RETAIL")
                put("UserTokens", JSONArray().put(xblToken))
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }
        val xstsResp = postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsReq)
        val xstsToken = xstsResp.getString("Token")

        // 3. Minecraft Services Login
        val mcReq = JSONObject().apply {
            put("identityToken", "XBL3.0 x=$uhs;$xstsToken")
        }
        val mcResp = postJson(
            "https://api.minecraftservices.com/authentication/login_with_xbox",
            mcReq
        )
        val mcAccessToken = mcResp.getString("access_token")
        val expiresIn = mcResp.optLong("expires_in", 86400L)

        // 4. Verify Ownership (Entitlements)
        val entitlements = getJson(
            "https://api.minecraftservices.com/entitlements/mcstore",
            mcAccessToken
        )
        val items = entitlements.optJSONArray("items")
        val ownsGame = items != null && items.length() > 0
        if (!ownsGame) {
            throw IllegalStateException(
                "This Microsoft account does not own Minecraft: Java Edition."
            )
        }

        // 5. Fetch Player Profile
        val profile = getJson(
            "https://api.minecraftservices.com/minecraft/profile",
            mcAccessToken
        )
        return MinecraftAccount(
            username = profile.getString("name"),
            uuid = profile.getString("id"),
            accessToken = mcAccessToken,
            ownsGame = true,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L
        )
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    private fun postForm(url: String, formBody: String): JSONObject {
        val resp = postFormRaw(url, formBody)
        if (resp.has("error")) {
            throw IllegalStateException(resp.optString("error_description", resp.getString("error")))
        }
        return resp
    }

    private fun postFormRaw(url: String, formBody: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        OutputStreamWriter(conn.outputStream).use { it.write(formBody) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return JSONObject(stream.bufferedReader().use { it.readText() })
    }

    private fun postJson(url: String, body: JSONObject): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("HTTP ${conn.responseCode}: $text")
        }
        return JSONObject(text)
    }

    private fun getJson(url: String, bearerToken: String): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $bearerToken")
            setRequestProperty("Accept", "application/json")
        }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream.bufferedReader().use { it.readText() }
        if (conn.responseCode !in 200..299) {
            throw IllegalStateException("HTTP ${conn.responseCode}: $text")
        }
        return JSONObject(text)
    }
}
