package com.localvault.app.data.local.db

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromPostType(value: PostType): String = value.name

    @TypeConverter
    fun toPostType(value: String): PostType =
        runCatching { PostType.valueOf(value) }.getOrDefault(PostType.TEXT)
}
