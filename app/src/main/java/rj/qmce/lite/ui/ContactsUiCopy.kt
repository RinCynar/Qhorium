package rj.qmce.lite.ui

import java.util.Locale

object ContactsUiCopy {
    private fun language(): String {
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        return if (lang == "zh" || lang == "ja") lang else "en"
    }

    fun sortTitle(): String = when (language()) {
        "zh" -> "联系人排序"
        "ja" -> "連絡先の並び替え"
        else -> "Contacts Sort"
    }

    fun sortModeGroup(): String = when (language()) {
        "zh" -> "分组"
        "ja" -> "グループ"
        else -> "Group"
    }

    fun sortModeGroupDesc(): String = when (language()) {
        "zh" -> "按分组名称排序，组内按昵称排序"
        "ja" -> "グループ名順、グループ内はニックネーム順"
        else -> "Order by group name, nickname inside group"
    }

    fun sortModeName(): String = when (language()) {
        "zh" -> "名称"
        "ja" -> "名前"
        else -> "Name"
    }

    fun sortModeNameDesc(): String = when (language()) {
        "zh" -> "合并所有分组，统一按昵称排序"
        "ja" -> "すべてのグループを統合し、ニックネーム順に並び替え"
        else -> "Merge all groups, order by nickname"
    }

    fun sortModeOnline(): String = when (language()) {
        "zh" -> "在线"
        "ja" -> "オンライン"
        else -> "Online"
    }

    fun sortModeOnlineDesc(): String = when (language()) {
        "zh" -> "在线分组置顶，组内按昵称排序"
        "ja" -> "オンライングループを先頭に、グループ内はニックネーム順"
        else -> "Online group above offline, nickname inside group"
    }

    fun categoryAllFriends(): String = when (language()) {
        "zh" -> "全部好友"
        "ja" -> "すべての友達"
        else -> "All Friends"
    }

    fun categoryOnline(): String = when (language()) {
        "zh" -> "在线"
        "ja" -> "オンライン"
        else -> "Online"
    }

    fun categoryOffline(): String = when (language()) {
        "zh" -> "非在线"
        "ja" -> "オフライン"
        else -> "Offline"
    }
}
