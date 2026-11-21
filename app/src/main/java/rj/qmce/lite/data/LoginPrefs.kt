package rj.qmce.lite.data

import android.content.Context
import com.tencent.qphone.base.remote.SimpleAccount
import mqq.app.MobileQQ
import rj.qmce.lite.kernel.KernelBridge

object LoginPrefs {
    private const val PREFS_NAME = "qmce_login"
    private const val KEY_ACCOUNT = "account"
    private const val KEY_SAVED_UINS_CSV = "saved_uins_csv"
    private const val KEY_ACCOUNT_PREFIX = "account_"
    private const val KEY_NICK_PREFIX = "nick_"
    private const val KEY_AVATAR_PREFIX = "avatar_"
    private const val KEY_TIME_PREFIX = "time_"

    data class SavedAccount(
        val uin: String,
        val nickname: String = "",
        val avatarPath: String = "",
        val isCurrent: Boolean = false,
        val lastLoginTime: Long = 0L,
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAccount(context: Context): SimpleAccount? {
        val stored = prefs(context).getString(KEY_ACCOUNT, null) ?: return null
        return runCatching { SimpleAccount.parseSimpleAccount(stored) }.getOrNull()
            ?.takeIf { it.isLogined }
    }

    private fun getSavedUins(p: android.content.SharedPreferences): List<String> {
        return p.getString(KEY_SAVED_UINS_CSV, "")
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    fun saveAccount(
        context: Context,
        account: SimpleAccount,
        nickname: String = "",
        avatarPath: String = "",
    ) {
        val p = prefs(context)
        val uin = account.uin
        val uins = (listOf(uin) + getSavedUins(p)).distinct()
        val editor = p.edit()
            .putString(KEY_ACCOUNT, account.toStoreString())
            .putString(KEY_ACCOUNT_PREFIX + uin, account.toStoreString())
            .putString(KEY_SAVED_UINS_CSV, uins.joinToString(","))
            .putLong(KEY_TIME_PREFIX + uin, System.currentTimeMillis())
        if (nickname.isNotBlank()) {
            editor.putString(KEY_NICK_PREFIX + uin, nickname)
        }
        if (avatarPath.isNotBlank()) {
            editor.putString(KEY_AVATAR_PREFIX + uin, avatarPath)
        }
        editor.commit()
    }

    fun updateAccountProfile(
        context: Context,
        uin: String,
        nickname: String? = null,
        avatarPath: String? = null,
    ) {
        if (uin.isBlank()) return
        val p = prefs(context)
        val editor = p.edit()
        if (nickname != null) {
            editor.putString(KEY_NICK_PREFIX + uin, nickname)
        }
        if (avatarPath != null) {
            editor.putString(KEY_AVATAR_PREFIX + uin, avatarPath)
        }
        editor.apply()
    }

    fun getSavedAccounts(context: Context): List<SavedAccount> {
        val p = prefs(context)
        val currentUin = loadAccount(context)?.uin.orEmpty()
        val savedUins = getSavedUins(p).toMutableList()
        if (currentUin.isNotBlank() && currentUin !in savedUins) {
            savedUins.add(0, currentUin)
        }
        val msfAccounts = runCatching { MobileQQ.sMobileQQ?.allAccounts }.getOrNull().orEmpty()
        for (acc in msfAccounts) {
            val u = acc.uin.orEmpty()
            if (u.isNotBlank() && u !in savedUins) {
                savedUins.add(u)
                if (p.getString(KEY_ACCOUNT_PREFIX + u, null) == null) {
                    p.edit().putString(KEY_ACCOUNT_PREFIX + u, acc.toStoreString()).apply()
                }
            }
        }
        val selfProfile = KernelBridge.getSelfProfileService()
        return savedUins.map { uin ->
            val nick = p.getString(KEY_NICK_PREFIX + uin, null)?.takeIf { it.isNotBlank() }
                ?: runCatching { selfProfile?.getCurrentAccountNickName(uin) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: uin
            val avatar = p.getString(KEY_AVATAR_PREFIX + uin, null)?.takeIf { it.isNotBlank() }
                ?: runCatching { selfProfile?.getCurrentAccountAvatarPath(uin) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: ""
            val time = p.getLong(KEY_TIME_PREFIX + uin, 0L)
            SavedAccount(
                uin = uin,
                nickname = nick,
                avatarPath = avatar,
                isCurrent = (uin == currentUin),
                lastLoginTime = time,
            )
        }.sortedWith(compareByDescending<SavedAccount> { it.isCurrent }.thenByDescending { it.lastLoginTime })
    }

    fun switchAccount(context: Context, targetUin: String): SimpleAccount? {
        val p = prefs(context)
        val raw = p.getString(KEY_ACCOUNT_PREFIX + targetUin, null)
        val account = if (!raw.isNullOrBlank()) {
            runCatching { SimpleAccount.parseSimpleAccount(raw) }.getOrNull()
        } else {
            runCatching {
                MobileQQ.sMobileQQ?.allAccounts?.firstOrNull { it.uin == targetUin }
            }.getOrNull()
        }
        if (account != null && account.isLogined) {
            saveAccount(context, account)
            return account
        }
        return null
    }

    fun removeAccount(context: Context, uin: String): Boolean {
        val p = prefs(context)
        val currentUin = loadAccount(context)?.uin.orEmpty()
        val remaining = getSavedUins(p).filterNot { it == uin }
        val editor = p.edit()
            .putString(KEY_SAVED_UINS_CSV, remaining.joinToString(","))
            .remove(KEY_ACCOUNT_PREFIX + uin)
            .remove(KEY_NICK_PREFIX + uin)
            .remove(KEY_AVATAR_PREFIX + uin)
            .remove(KEY_TIME_PREFIX + uin)
        if (currentUin == uin) {
            val nextUin = remaining.firstOrNull()
            if (nextUin != null) {
                val nextRaw = p.getString(KEY_ACCOUNT_PREFIX + nextUin, null)
                if (nextRaw != null) {
                    editor.putString(KEY_ACCOUNT, nextRaw)
                } else {
                    editor.remove(KEY_ACCOUNT)
                }
            } else {
                editor.remove(KEY_ACCOUNT)
            }
        }
        return editor.commit()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_ACCOUNT).apply()
    }
}
