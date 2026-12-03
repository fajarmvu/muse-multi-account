package com.adpai.musemulti

/**
 * Daftar slot akun — hardcode seperti aslinya. Tambah slot = tambah satu
 * Activity di AndroidManifest (dengan android:process=":acc_xxx" sendiri)
 * + satu entri di sini + satu subclass MuseActivity di SlotActivities.kt.
 */
object AccountRegistry {

    data class Slot(
        val id: String,
        val defaultName: String,
        val activity: Class<out MuseActivity>,
    )

    val slots: List<Slot> = listOf(
        Slot("dhy", "Dhy", MuseDhyActivity::class.java),
        Slot("elio", "Elio", MuseElioActivity::class.java),
        Slot("myon", "Myon", MuseMyonActivity::class.java),
        Slot("acc_04", "Akun 4", MuseAcc04Activity::class.java),
        Slot("acc_05", "Akun 5", MuseAcc05Activity::class.java),
        Slot("acc_06", "Akun 6", MuseAcc06Activity::class.java),
        Slot("acc_07", "Akun 7", MuseAcc07Activity::class.java),
        Slot("acc_08", "Akun 8", MuseAcc08Activity::class.java),
        Slot("acc_09", "Akun 9", MuseAcc09Activity::class.java),
        Slot("acc_10", "Akun 10", MuseAcc10Activity::class.java),
    )

    fun slotById(id: String): Slot? = slots.firstOrNull { it.id == id }
}
