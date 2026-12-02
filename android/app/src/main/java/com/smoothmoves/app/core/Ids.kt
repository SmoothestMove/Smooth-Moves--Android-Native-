package com.smoothmoves.app.core

import java.util.Locale
import java.util.UUID

object Ids {
    private val UUID_V4_REGEX = Regex(
        "^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$",
    )

    const val TEMPLATE_TASK_PREFIX = "tpl-"
    const val SYSTEM_CATEGORY_PREFIX = "cat-"
    const val SYSTEM_SPACE_PREFIX = "spc-"
    const val CATEGORY_MISCELLANEOUS_ID = "cat-miscellaneous"

    fun newId(): String = UUID.randomUUID().toString().lowercase(Locale.ROOT)

    fun isValidUuidV4(id: String): Boolean = UUID_V4_REGEX.matches(id)

    fun templateTaskId(templateKey: String): String = "$TEMPLATE_TASK_PREFIX$templateKey"

    fun systemCategoryId(systemKey: String): String = "$SYSTEM_CATEGORY_PREFIX$systemKey"

    fun systemSpaceId(systemKey: String): String = "$SYSTEM_SPACE_PREFIX$systemKey"
}
