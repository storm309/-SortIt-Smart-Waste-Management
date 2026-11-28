package com.sortit.app.data.local

import androidx.room.TypeConverter
import com.sortit.app.model.BinStatus
import com.sortit.app.model.WasteCategory
import java.util.Date

/**
 * Room Type Converters for Enums, Dates, and Collections
 * Room type converters for dates, waste categories, and bin status enums.
 */
class Converters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Date? = value?.let { Date(it) }

    @TypeConverter
    fun dateToTimestamp(date: Date?): Long? = date?.time

    @TypeConverter
    fun fromWasteCategory(category: WasteCategory?): String? = category?.name

    @TypeConverter
    fun toWasteCategory(value: String?): WasteCategory? =
        value?.let { runCatching { WasteCategory.valueOf(it) }.getOrDefault(WasteCategory.RECYCLABLE_DRY) }

    @TypeConverter
    fun fromBinStatus(status: BinStatus?): String? = status?.name

    @TypeConverter
    fun toBinStatus(value: String?): BinStatus? =
        value?.let { runCatching { BinStatus.valueOf(it) }.getOrDefault(BinStatus.OPERATIONAL) }
}
