package io.github.freewebmovement.android.noui

import android.content.Context
import android.util.Log
import io.github.freewebmovement.fwmc.R
import java.io.File

/**
 * 默认不预置任何种子服务器：客户端默认无网络，必须由用户手动添加种子 IP:端口。
 *
 * 仅做旧版本清理：如果旧版自动生成的 seeds.txt 只包含旧的默认种子，
 * 则删除该文件，避免升级后仍然自动联网。
 */
object SeedList {
    private const val TAG = "SeedList"
    private const val FILE_NAME = "seeds.txt"
    private const val LEGACY_DEFAULT = "69.171.73.252:20260"

    fun ensure(context: Context, rootDir: File) {
        runCatching {
            val target = File(rootDir, FILE_NAME)
            if (!target.exists()) return
            val userLines = target.readText()
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
            if (userLines == listOf(LEGACY_DEFAULT)) {
                target.delete()
                Log.i(TAG, "Removed legacy bundled default seed list: ${target.absolutePath}")
            }
        }.onFailure { Log.w(TAG, "Failed to clean legacy default seed list", it) }
    }
}
