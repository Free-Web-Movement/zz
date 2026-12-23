package io.github.freewebmovement.android.noui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import rs.zz.coin.FwmcApi
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** 完整用户资料（与 Rust UserProfile 字段一一对应），头像为 Base64 data URI。 */
data class UserProfileData(
    val name: String = "",
    val nickname: String = "",
    val avatar: String = "",
    val notes: String = "",
    val addedAt: Long = 0L,
    val gender: String = "",
    val age: Int = 0,
    val country: String = "",
    val ethnicity: String = "",
    val bloodType: String = "",
    val heightCm: Int = 0,
    val weightKg: Int = 0,
    val education: String = "",
    val homeAddress: String = "",
    val occupation: String = "",
    val zodiac: String = "",
    val province: String = "",
    val city: String = "",
    val county: String = "",
    val town: String = "",
    val village: String = "",
) {
    val displayName: String get() = nickname.ifEmpty { name }
}

/**
 * 跨节点公开资料（昵称 + 全部 profile 字段 + Base64 头像）同步：
 * - 本机资料以 Base64 data URI 随 profile 推送到所连接的父节点；
 * - 读取所有地址资料时通过父节点 /api/profile API 拉取。
 */
object ProfileSync {
    private data class Entry(val at: Long, val profile: UserProfileData)
    private val cache = ConcurrentHashMap<String, Entry>()
    @Volatile private var cacheDir: File? = null
    @Volatile private var lastPushFingerprint: String = ""
    @Volatile private var lastPushAt: Long = 0L
    @Volatile private var cachedSelfAddress: String = ""
    @Volatile private var cachedSelfAddressAt: Long = 0L
    private const val CACHE_TTL_MS = 10_000L

    fun init(fwmcRootDir: File) {
        val dir = File(fwmcRootDir, "profile_cache")
        runCatching { dir.mkdirs() }
        cacheDir = dir
    }

    private suspend fun selfAddress(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val c = cachedSelfAddress
        if (c.isNotEmpty() && now - cachedSelfAddressAt < 30_000L) return@withContext c
        val addr = runCatching { JSONObject(FwmcApi.getData()).optString("my_address") }.getOrDefault("")
        if (addr.isNotEmpty()) {
            cachedSelfAddress = addr
            cachedSelfAddressAt = now
        }
        addr
    }

    private fun normalizeAvatar(raw: String): String {
        val a = raw.trim()
        if (a.isEmpty()) return ""
        if (a.startsWith("data:image")) return a
        if (a.length > 64 && a.matches(Regex("^[A-Za-z0-9+/=\\s]+$"))) {
            return "data:image/jpeg;base64,$a"
        }
        return ""
    }

    private fun parseProfileObject(o: JSONObject): UserProfileData? {
        val p = UserProfileData(
            name = o.optString("name"),
            nickname = o.optString("nickname"),
            avatar = normalizeAvatar(o.optString("avatar_path")),
            notes = o.optString("notes"),
            addedAt = o.optLong("added_at", 0L),
            gender = o.optString("gender"),
            age = o.optInt("age", 0),
            country = o.optString("country"),
            ethnicity = o.optString("ethnicity"),
            bloodType = o.optString("blood_type"),
            heightCm = o.optInt("height_cm", 0),
            weightKg = o.optInt("weight_kg", 0),
            education = o.optString("education"),
            homeAddress = o.optString("home_address"),
            occupation = o.optString("occupation"),
            zodiac = o.optString("zodiac"),
            province = o.optString("province"),
            city = o.optString("city"),
            county = o.optString("county"),
            town = o.optString("town"),
            village = o.optString("village"),
        )
        if (p.displayName.isEmpty() && p.avatar.isEmpty() && p.notes.isEmpty() &&
            p.gender.isEmpty() && p.age == 0 && p.country.isEmpty() && p.occupation.isEmpty()
        ) return null
        return p
    }

    private fun parseProfile(raw: String): UserProfileData? {
        val o = JSONObject(raw).optJSONObject("profile") ?: return null
        return parseProfileObject(o)
    }

    private fun toJson(profile: UserProfileData): JSONObject {
        val o = JSONObject()
        o.put("name", profile.name)
        o.put("nickname", profile.nickname)
        o.put("avatar_path", profile.avatar)
        o.put("notes", profile.notes)
        o.put("added_at", profile.addedAt)
        o.put("gender", profile.gender)
        o.put("age", profile.age)
        o.put("country", profile.country)
        o.put("ethnicity", profile.ethnicity)
        o.put("blood_type", profile.bloodType)
        o.put("height_cm", profile.heightCm)
        o.put("weight_kg", profile.weightKg)
        o.put("education", profile.education)
        o.put("home_address", profile.homeAddress)
        o.put("occupation", profile.occupation)
        o.put("zodiac", profile.zodiac)
        o.put("province", profile.province)
        o.put("city", profile.city)
        o.put("county", profile.county)
        o.put("town", profile.town)
        o.put("village", profile.village)
        return JSONObject().put("profile", o)
    }

    private fun cacheFile(address: String): File? {
        val dir = cacheDir ?: return null
        val safe = address.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (safe.isEmpty()) return null
        return File(dir, "$safe.json")
    }

    private fun readDisk(address: String): UserProfileData? {
        val f = cacheFile(address) ?: return null
        if (!f.isFile) return null
        return runCatching { parseProfile(f.readText()) }.getOrNull()
    }

    private fun writeDisk(address: String, profile: UserProfileData) {
        val f = cacheFile(address) ?: return
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(toJson(profile).toString())
            if (!tmp.renameTo(f)) {
                f.writeText(toJson(profile).toString())
                tmp.delete()
            }
        }
    }

    private fun merge(primary: UserProfileData?, secondary: UserProfileData?): UserProfileData? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        return primary.copy(
            name = primary.name.ifEmpty { secondary.name },
            nickname = primary.nickname.ifEmpty { secondary.nickname },
            avatar = primary.avatar.ifEmpty { secondary.avatar },
            notes = primary.notes.ifEmpty { secondary.notes },
            addedAt = if (primary.addedAt != 0L) primary.addedAt else secondary.addedAt,
            gender = primary.gender.ifEmpty { secondary.gender },
            age = if (primary.age != 0) primary.age else secondary.age,
            country = primary.country.ifEmpty { secondary.country },
            ethnicity = primary.ethnicity.ifEmpty { secondary.ethnicity },
            bloodType = primary.bloodType.ifEmpty { secondary.bloodType },
            heightCm = if (primary.heightCm != 0) primary.heightCm else secondary.heightCm,
            weightKg = if (primary.weightKg != 0) primary.weightKg else secondary.weightKg,
            education = primary.education.ifEmpty { secondary.education },
            homeAddress = primary.homeAddress.ifEmpty { secondary.homeAddress },
            occupation = primary.occupation.ifEmpty { secondary.occupation },
            zodiac = primary.zodiac.ifEmpty { secondary.zodiac },
            province = primary.province.ifEmpty { secondary.province },
            city = primary.city.ifEmpty { secondary.city },
            county = primary.county.ifEmpty { secondary.county },
            town = primary.town.ifEmpty { secondary.town },
            village = primary.village.ifEmpty { secondary.village },
        )
    }

    suspend fun parentBase(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject(FwmcApi.getConnections())
            val peers = obj.optJSONArray("peers") ?: return@runCatching null
            for (i in 0 until peers.length()) {
                val p = peers.optJSONObject(i) ?: continue
                val hasLink = p.optBoolean("connected", false) ||
                    p.optJSONObject("outbound") != null || p.optJSONObject("inbound") != null
                val ip = p.optString("ip")
                if (hasLink && ip.isNotEmpty() && ip != "127.0.0.1:20260") return@runCatching ip
            }
            null
        }.getOrNull()
    }

    suspend fun fetchServerProfile(base: String, address: String): UserProfileData? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(address, "UTF-8")
                conn = (URL("http://$base/api/profile?address=$encoded").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 4000
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseProfile(body)
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    /**
     * 先读缓存：缓存未过期直接返回同一实例（避免无谓重绘）。
     * 过期后从 API 拉取并**与缓存比较**：相同则只刷新时间戳并复用旧实例，
     * 只有资料真正变化时才替换缓存并返回新值。
     */
    suspend fun resolve(address: String, force: Boolean = false): UserProfileData? {
        if (address.isEmpty()) return null
        val now = System.currentTimeMillis()
        val cached = cache[address]
        if (cached != null && !force && now - cached.at <= CACHE_TTL_MS) return cached.profile
        val base = parentBase()
        val remote = if (!base.isNullOrEmpty()) {
            runCatching { fetchServerProfile(base, address) }.getOrNull()
        } else null
        val local = runCatching { parseProfile(FwmcApi.getProfile(address)) }.getOrNull()
        // 本机自己的资料以本地为准；其它节点以父节点 API 为准，本地仅补缺失字段。
        val isSelf = address == selfAddress()
        val fetched = if (isSelf) merge(local, remote) else merge(remote, local)
        if (fetched == null) {
            // 拉取失败时保留旧缓存，避免头像/昵称消失导致闪烁。
            if (cached != null) {
                cache[address] = Entry(now, cached.profile)
                return cached.profile
            }
            val disk = readDisk(address)
            if (disk != null) {
                cache[address] = Entry(now, disk)
                return disk
            }
            return null
        }
        if (cached != null && cached.profile == fetched) {
            // 内容未变：不重复写磁盘、不更新内存时间戳以外的对象。
            cache[address] = Entry(now, cached.profile)
            return cached.profile
        }
        val disk = readDisk(address)
        if (disk == fetched) {
            cache[address] = Entry(now, disk)
            return disk
        }
        cache[address] = Entry(now, fetched)
        writeDisk(address, fetched)
        return fetched
    }

    /** 只读取缓存（内存优先，缺失时读磁盘缓存），供页面首屏立即渲染避免闪烁。 */
    fun cached(address: String): UserProfileData? {
        cache[address]?.profile?.let { return it }
        val disk = readDisk(address) ?: return null
        cache[address] = Entry(System.currentTimeMillis(), disk)
        return disk
    }

    /** 读取本地 profile（JNI，本地磁盘），用于进程重启后首屏兜底。 */
    suspend fun local(address: String): UserProfileData? = withContext(Dispatchers.IO) {
        if (address.isEmpty()) return@withContext null
        runCatching { parseProfile(FwmcApi.getProfile(address)) }.getOrNull()?.also { p ->
            val old = cache[address]
            if (old == null) {
                cache[address] = Entry(System.currentTimeMillis(), p)
                if (readDisk(address) != p) writeDisk(address, p)
            }
        }
    }

    suspend fun refresh(address: String): UserProfileData? = resolve(address, force = true)

    /** 把当前账号完整资料（含 Base64 头像）推送到父节点；变化或超过 30s 才发。 */
    suspend fun pushSelfProfile(force: Boolean = false) {
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = JSONObject(FwmcApi.getProfile("")).optJSONObject("profile") ?: return@runCatching
                val name = raw.optString("nickname").ifEmpty { raw.optString("name") }
                val avatar = normalizeAvatar(raw.optString("avatar_path"))
                if (avatar.isNotEmpty()) raw.put("avatar_path", avatar)
                val fp = name + "|" + avatar.length + "|" + raw.toString().hashCode()
                val now = System.currentTimeMillis()
                if (!force && fp == lastPushFingerprint) return@runCatching
                val base = parentBase() ?: return@runCatching
                val self = JSONObject(FwmcApi.getData()).optString("my_address")
                if (self.isEmpty()) return@runCatching
                val encoded = URLEncoder.encode(self, "UTF-8")
                postJson("http://$base/api/profile?address=$encoded", raw.toString().toByteArray())
                lastPushFingerprint = fp
                lastPushAt = now
            }
        }
    }

    /** 清空公共资料缓存（内存 + 磁盘），仅用于清空公共数据库时调用。 */
    fun clearCache() {
        cache.clear()
        lastPushFingerprint = ""
        lastPushAt = 0L
        cachedSelfAddress = ""
        cachedSelfAddressAt = 0L
        cacheDir?.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun postJson(url: String, body: ByteArray) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 6000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(body) }
            conn.responseCode
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
    }
}
