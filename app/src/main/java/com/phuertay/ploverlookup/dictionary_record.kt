package com.phuertay.ploverlookup

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dictionary")
data class Dictionary(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "built_in")
    val builtIn: Boolean,
    @ColumnInfo(name = "enabled")
    val enabled: Boolean,
    @ColumnInfo(name = "entry_count")
    val entryCount: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "engine_kind")
    val engineKind: String? = null,
    @ColumnInfo(name = "engine_dir")
    val engineDir: String? = null,
    @ColumnInfo(name = "bundle_id")
    val bundleId: String? = null,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
)
