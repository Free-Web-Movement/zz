package io.github.freewebmovement.android.noui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import org.json.JSONObject
import rs.zz.coin.FwmcService

/**
 * Unified service access for Android frontends.
 *
 * - Server/managed services: delegated to fwmc via [FwmcService] JNI.
 * - Client/external-app services: resolved by package id and opened via Intent;
 *   zz does not embed the client implementation.
 *
 * Response shape (JSON string):
 *   {"success":true/false, "name":"...", "action":"...", ...}
 */
object ServiceAccess {

    data class ExternalApp(
        val serviceName: String,
        val packageId: String,
        val label: String,
    )

    /** Well-known external client apps; empty until a service is registered. */
    val knownExternalClients: List<ExternalApp> = emptyList()

    fun list(): String = runCatching { FwmcService.list() }
        .getOrElse { err("list", it) }

    fun status(name: String): String = runCatching { FwmcService.status(name) }
        .getOrElse { err(name, it) }

    /**
     * Start/open a service. For external-app clients, [context] is required to
     * launch the installed app; [configJson] is ignored for external apps.
     */
    fun start(context: Context?, name: String, configJson: String = ""): String {
        return runCatching {
            val raw = FwmcService.start(name, configJson)
            val obj = JSONObject(raw)
            if (obj.optString("action") == "open_external_app") {
                val pkg = androidPackage(obj) ?: externalPackageFor(name)
                val pwa = pwaUrl(obj)
                if (pkg.isNullOrBlank()) {
                    if (!pwa.isNullOrBlank()) {
                        val ctx = context ?: return JSONObject()
                            .put("success", false)
                            .put("name", name)
                            .put("error", "context required to open PWA")
                            .put("pwa_url", pwa)
                            .toString()
                        return openPwa(ctx, name, pwa)
                    }
                    return raw
                }
                val ctx = context ?: return JSONObject()
                    .put("success", false)
                    .put("name", name)
                    .put("error", "context required to open external app")
                    .put("package_id", pkg)
                    .toString()
                return openExternalApp(ctx, name, pkg)
            }
            raw
        }.getOrElse { err(name, it) }
    }

    fun stop(name: String): String = runCatching { FwmcService.stop(name) }
        .getOrElse { err(name, it) }

    fun isAppInstalled(context: Context, packageId: String): Boolean = try {
        context.packageManager.getPackageInfo(packageId, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Throwable) {
        false
    }

    /**
     * Open an installed external service app by package id. No embedding.
     * Falls back to market/details page if not installed.
     */
    fun openExternalApp(context: Context, serviceName: String, packageId: String): String {
        return runCatching {
            val pm = context.packageManager
            val launch = pm.getLaunchIntentForPackage(packageId)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                JSONObject()
                    .put("success", true)
                    .put("name", serviceName)
                    .put("action", "opened_external_app")
                    .put("package_id", packageId)
                    .toString()
            } else {
                // Not installed: try to open app details/market.
                val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val details = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageId"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching { context.startActivity(market); true }
                    .getOrElse { runCatching { context.startActivity(details); true }.getOrDefault(false) }
                JSONObject()
                    .put("success", false)
                    .put("name", serviceName)
                    .put("action", if (opened) "opened_app_store" else "app_not_found")
                    .put("package_id", packageId)
                    .put("error", "app not installed: $packageId")
                    .toString()
            }
        }.getOrElse { err(serviceName, it) }
    }

    /**
     * Open a service's PWA entry point in the browser. `package_ids` are only
     * for native app clients; browser clients use the registered PWA URL.
     */
    fun openPwa(context: Context, serviceName: String, pwaUrl: String): String {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(pwaUrl))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            JSONObject()
                .put("success", true)
                .put("name", serviceName)
                .put("action", "opened_pwa")
                .put("pwa_url", pwaUrl)
                .toString()
        }.getOrElse { err(serviceName, it) }
    }

    /**
     * Picks an Android package id from the `package_ids` array. Each platform
     * group carries an `ids` array because Android may have several packages.
     */
    private fun androidPackage(obj: JSONObject): String? {
        val groups = obj.optJSONArray("package_ids") ?: return null
        for (i in 0 until groups.length()) {
            val group = groups.optJSONObject(i) ?: continue
            if (group.optString("platform") != "android") continue
            val ids = group.optJSONArray("ids") ?: continue
            for (j in 0 until ids.length()) {
                val id = ids.optString(j)
                if (id.isNotBlank()) return id
            }
        }
        return null
    }

    private fun pwaUrl(obj: JSONObject): String? =
        obj.optString("pwa_url").takeIf { it.isNotBlank() }

    private fun externalPackageFor(name: String): String? =
        knownExternalClients.firstOrNull { it.serviceName == name }?.packageId

    private fun err(name: String, t: Throwable): String = JSONObject()
        .put("success", false)
        .put("name", name)
        .put("error", t.message ?: t.toString())
        .toString()
}
