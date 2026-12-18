package com.fawj3.cardreader.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "jobs")
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceType: String,            // "pdf" | "images" | "camera"
    val pageCount: Int = 0,
    val status: String = STATUS_QUEUED, // queued | running | paused | done | stopped
) {
    companion object {
        const val STATUS_QUEUED = "queued"; const val STATUS_RUNNING = "running"; const val STATUS_PAUSED = "paused"
        const val STATUS_DONE = "done"; const val STATUS_STOPPED = "stopped"
    }
}

@Entity(tableName = "pages", primaryKeys = ["jobId", "page"])
data class PageEntity(
    val jobId: Long,
    val page: Int,
    val status: Int = PENDING,         // 0 pending, 1 done, 2 failed
    val resultJson: String = "",
    val error: String = "",
    val millis: Long = 0,
    val doneAt: Long = 0,
) {
    companion object { const val PENDING = 0; const val DONE = 1; const val FAILED = 2 }
}

@Entity(tableName = "person_edits", primaryKeys = ["jobId", "nid"])
data class PersonEditEntity(val jobId: Long, val nid: String, val json: String)

@Entity(tableName = "family_edits", primaryKeys = ["jobId", "key"])
data class FamilyEditEntity(val jobId: Long, val key: String, val json: String)

/** The peshmerga list (spec v2: Settings → «لیستی پێشمەرگەکان»): name | UPN | national ID number (+ optional columns). */
@Entity(tableName = "roster", primaryKeys = ["nid", "upn"])
data class RosterEntity(
    val upn: String,
    val name: String,
    val nid: String,
    val zNo: String = "",
    val rank: String = "",
    val grp: String = "",
    val unit: String = "",
    val mobile: String = "",
)

@Dao
interface RosterDao {
    @Query("SELECT * FROM roster") suspend fun all(): List<RosterEntity>
    @Query("SELECT COUNT(*) FROM roster") suspend fun count(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(r: List<RosterEntity>)
    @Query("DELETE FROM roster") suspend fun clear()
    @Transaction suspend fun replace(r: List<RosterEntity>) { clear(); insert(r) }
}

@Dao
interface JobDao {
    @Query("SELECT * FROM jobs ORDER BY createdAt DESC") fun jobs(): Flow<List<JobEntity>>
    @Query("SELECT * FROM jobs WHERE id = :id") fun job(id: Long): Flow<JobEntity?>
    @Query("SELECT * FROM jobs WHERE id = :id") suspend fun get(id: Long): JobEntity?
    @Insert suspend fun insert(j: JobEntity): Long
    @Query("UPDATE jobs SET status = :s WHERE id = :id") suspend fun setStatus(id: Long, s: String)
    @Query("UPDATE jobs SET pageCount = :n WHERE id = :id") suspend fun setPageCount(id: Long, n: Int)
    @Query("UPDATE jobs SET title = :t WHERE id = :id") suspend fun rename(id: Long, t: String)
    @Query("DELETE FROM jobs WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM jobs") suspend fun deleteAll()

    @Query("SELECT * FROM pages WHERE jobId = :job ORDER BY page") fun pages(job: Long): Flow<List<PageEntity>>
    @Query("SELECT * FROM pages WHERE jobId = :job ORDER BY page") suspend fun pagesNow(job: Long): List<PageEntity>
    @Query("SELECT * FROM pages WHERE jobId = :job AND status = 0 ORDER BY page") suspend fun pending(job: Long): List<PageEntity>
    @Upsert suspend fun upsertPage(p: PageEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertPages(p: List<PageEntity>)
    @Query("UPDATE pages SET status = 0, error = '' WHERE jobId = :job AND status = 2") suspend fun retryFailed(job: Long)
    @Query("DELETE FROM pages WHERE jobId = :job") suspend fun deletePages(job: Long)

    @Query("SELECT * FROM person_edits WHERE jobId = :job") fun personEdits(job: Long): Flow<List<PersonEditEntity>>
    @Upsert suspend fun upsertPersonEdit(e: PersonEditEntity)
    @Query("SELECT * FROM person_edits WHERE jobId = :job AND nid = :nid") suspend fun personEdit(job: Long, nid: String): PersonEditEntity?
    @Query("SELECT * FROM family_edits WHERE jobId = :job") fun familyEdits(job: Long): Flow<List<FamilyEditEntity>>
    @Upsert suspend fun upsertFamilyEdit(e: FamilyEditEntity)
    @Query("SELECT * FROM family_edits WHERE jobId = :job AND `key` = :key") suspend fun familyEdit(job: Long, key: String): FamilyEditEntity?
    @Query("DELETE FROM person_edits WHERE jobId = :job") suspend fun deletePersonEdits(job: Long)
    @Query("DELETE FROM family_edits WHERE jobId = :job") suspend fun deleteFamilyEdits(job: Long)
}

/** v4 guided capture: one profile per peshmerga (by UPN). */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val upn: String,
    val setupDone: Boolean = false,
    val marriageDate: String = "",
    val contractNo: String = "",
    val mobile: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** One card of a profile. [readJson] = the back and/or front as read (PageResult JSON); [editsJson] = typed values. */
@Entity(tableName = "slot")
data class SlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val upn: String,
    val role: String,
    val ord: Int,
    val frontPath: String = "",
    val backPath: String = "",
    val nid: String = "",
    val readJson: String = "",
    val editsJson: String = "",
    val status: String = "",
)

@Dao
interface GuidedDao {
    @Query("SELECT * FROM profile") fun profiles(): Flow<List<ProfileEntity>>
    @Query("SELECT * FROM profile WHERE upn = :upn") fun profile(upn: String): Flow<ProfileEntity?>
    @Query("SELECT * FROM profile WHERE upn = :upn") suspend fun getProfile(upn: String): ProfileEntity?
    @Upsert suspend fun upsertProfile(p: ProfileEntity)
    @Query("SELECT * FROM slot ORDER BY upn, ord") fun allSlots(): Flow<List<SlotEntity>>
    @Query("SELECT * FROM slot ORDER BY upn, ord") suspend fun allSlotsNow(): List<SlotEntity>
    @Query("SELECT * FROM slot WHERE upn = :upn ORDER BY ord") fun slots(upn: String): Flow<List<SlotEntity>>
    @Query("SELECT * FROM slot WHERE upn = :upn ORDER BY ord") suspend fun slotsNow(upn: String): List<SlotEntity>
    @Query("SELECT * FROM slot WHERE id = :id") suspend fun slot(id: Long): SlotEntity?
    @Query("SELECT * FROM slot WHERE nid = :nid AND nid != ''") suspend fun byNid(nid: String): List<SlotEntity>
    @Insert suspend fun insertSlots(s: List<SlotEntity>): List<Long>
    @Update suspend fun updateSlot(s: SlotEntity)
    @Query("DELETE FROM slot WHERE id = :id") suspend fun deleteSlot(id: Long)
}

@Database(entities = [JobEntity::class, PageEntity::class, PersonEditEntity::class, FamilyEditEntity::class, RosterEntity::class,
    ProfileEntity::class, SlotEntity::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun jobs(): JobDao
    abstract fun roster(): RosterDao
    abstract fun guided(): GuidedDao

    companion object {
        @Volatile private var inst: AppDb? = null

        /** v1 → v2: adds the roster table; jobs, pages and edits are kept. */
        val M1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `roster` (`upn` TEXT NOT NULL, `name` TEXT NOT NULL, `nid` TEXT NOT NULL, `zNo` TEXT NOT NULL, " +
                    "`rank` TEXT NOT NULL, `grp` TEXT NOT NULL, `unit` TEXT NOT NULL, `mobile` TEXT NOT NULL, PRIMARY KEY(`nid`, `upn`))")
            }
        }
        /** v2 → v3: guided capture tables; everything else is kept. */
        val M2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile` (`upn` TEXT NOT NULL, `setupDone` INTEGER NOT NULL, `marriageDate` TEXT NOT NULL, " +
                    "`contractNo` TEXT NOT NULL, `mobile` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`upn`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `slot` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `upn` TEXT NOT NULL, `role` TEXT NOT NULL, " +
                    "`ord` INTEGER NOT NULL, `frontPath` TEXT NOT NULL, `backPath` TEXT NOT NULL, `nid` TEXT NOT NULL, `readJson` TEXT NOT NULL, " +
                    "`editsJson` TEXT NOT NULL, `status` TEXT NOT NULL)")
            }
        }
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "cards.db").addMigrations(M1_2, M2_3).build().also { inst = it }
        }
    }
}
