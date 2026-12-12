package com.bernaferrari.calculator.data

import com.bernaferrari.calculator.platform.StringStore
import com.bernaferrari.calculator.domain.model.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.*

class MemoryStringStore : StringStore {
    private val values = mutableMapOf<String, String>()
    override fun get(key: String) = values[key]
    override fun put(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
}

class RepositoryTest {
    @Test fun sessionFallbackRetriesWritesAndProtectsUnreadableData() {
        val disk = MemoryStringStore()
        disk.put("history", "original")
        disk.put("preferences", "old")
        var offline = true
        var warnings = 0
        val store = SessionStore(object : StringStore {
            override fun get(key: String): String? {
                check(!offline)
                return disk.get(key)
            }

            override fun put(key: String, value: String?) {
                check(!offline)
                disk.put(key, value)
            }
        }) { warnings++ }
        assertNull(store.get("history"))
        store.put("preferences", null)
        assertEquals(2, warnings)
        offline = false
        assertNull(store.get("preferences"))
        store.put("preferences", "new")
        assertEquals("new", disk.get("preferences"))
        store.put("history", "local")
        assertEquals("original", disk.get("history"))
        assertEquals("local", store.get("history"))
    }

    @Test fun clearCapturesPendingWriteAndUndoCommitsOnce() = runTest {
        val storage = MemoryStringStore()
        var writes = 0
        val store = object : StringStore by storage {
            override fun put(key: String, value: String?) {
                if (key == "history") writes++
                storage.put(key, value)
            }
        }
        val repo = StoredHistoryRepository(store, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler))
        repo.insertCalculation(CalculationHistory(expression = "1+1", result = "2", timestamp = 1))
        // Start an insert and suspend at the dispatch to storage with the writer lock held.
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            repo.insertCalculation(CalculationHistory(expression = "2+2", result = "4", timestamp = 2))
        }
        val removed = repo.clearAllHistory()
        pending.await()
        assertEquals(listOf("4", "2"), removed.map { it.result })
        assertEquals(0, repo.getHistoryCount())
        repo.insertCalculation(CalculationHistory(expression = "3+3", result = "6", timestamp = 3))
        writes = 0
        repo.restoreHistory(removed)
        assertEquals(1, writes)
        repo.restoreHistory(removed)
        assertEquals(listOf("6", "4", "2"), StoredHistoryRepository(store).getAllHistory().first().map { it.result })
    }

    @Test fun staleNoteCannotResurrectDeletionAndUndoKeepsLatestNote() = runTest {
        val repo = StoredHistoryRepository(MemoryStringStore())
        repo.insertCalculation(CalculationHistory(expression = "2+2", result = "4"))
        val stale = repo.getAllHistory().first().single()
        repo.updateNote(stale.id, "new")
        val removed = assertNotNull(repo.deleteCalculation(stale))
        repo.updateNote(stale.id, "late")
        assertEquals(0, repo.getHistoryCount())
        repo.restoreHistory(listOf(removed))
        assertEquals("new", repo.getAllHistory().first().single().note)
    }

    @Test fun sameTimestampRowsOrderByIdAndEveryTimestampIsWritten() = runTest {
        val store = MemoryStringStore()
        val repository = StoredHistoryRepository(store)
        repository.insertCalculation(CalculationHistory(expression = "1+1", result = "2", timestamp = 1234L))
        repository.insertCalculation(CalculationHistory(expression = "2+2", result = "4", timestamp = 1234L))
        repository.insertCalculation(CalculationHistory(expression = "3+3", result = "6", timestamp = 1234L))
        // Same-millisecond rows stay in insertion order, newest first: the allocated id breaks the tie.
        assertEquals(listOf("6", "4", "2"), repository.getAllHistory().first().map { it.result })

        // Undo/edit reinserts the middle row with its original id: it must not jump ahead.
        val middle = repository.getAllHistory().first()[1]
        repository.deleteCalculation(middle)
        repository.insertCalculation(middle)
        assertEquals(listOf("6", "4", "2"), repository.getAllHistory().first().map { it.result })

        val reopened = StoredHistoryRepository(store)
        assertEquals(listOf("6", "4", "2"), reopened.getAllHistory().first().map { it.result })
        assertEquals("6", reopened.getRecentHistory(1).first().single().result)

        // Every timestamp is written explicitly, while untouched optional defaults stay omitted.
        val rows = Json.parseToJsonElement(store.get("history")!!).jsonArray
        assertTrue(rows.all { it.jsonObject.getValue("timestamp").jsonPrimitive.long == 1234L && "approximate" !in it.jsonObject && "note" !in it.jsonObject }, rows.toString())

        // A timestamp minted by the clock default at construction time is written too, even when
        // encoding happens in the very same millisecond.
        val newest = CalculationHistory(expression = "4+4", result = "8")
        repository.insertCalculation(newest)
        val row = Json.parseToJsonElement(store.get("history")!!).jsonArray.first { it.jsonObject["result"]!!.jsonPrimitive.content == "8" }
        assertEquals(newest.timestamp, row.jsonObject.getValue("timestamp").jsonPrimitive.long)
    }
    @Test fun deleteThenCalculateThenUndoKeepsBothEntries() = runTest {
        val store = MemoryStringStore()
        val repository = StoredHistoryRepository(store)
        repository.insertCalculation(CalculationHistory(expression = "1+1", result = "2"))
        val deleted = repository.getAllHistory().first().single()
        repository.deleteCalculation(deleted)
        // Recreate the repository too: the allocator must survive a fresh launch.
        val restored = StoredHistoryRepository(store)
        restored.insertCalculation(CalculationHistory(expression = "2+2", result = "4"))
        restored.insertCalculation(deleted)
        assertEquals(setOf("2", "4"), restored.getAllHistory().first().map { it.result }.toSet())
        assertEquals(2, StoredHistoryRepository(store).getHistoryCount())
    }

    @Test fun clearThenCalculateThenRestoreKeepsAllEntries() = runTest {
        val repository = StoredHistoryRepository(MemoryStringStore())
        repeat(3) { repository.insertCalculation(CalculationHistory(expression = "$it", result = "$it")) }
        val deleted = repository.getAllHistory().first()
        repository.clearAllHistory()
        repository.insertCalculation(CalculationHistory(expression = "9", result = "9"))
        deleted.forEach { repository.insertCalculation(it) }
        assertEquals(4, repository.getHistoryCount())
    }

    @Test fun preferencesRoundTripAndUpdatesPreserveOtherSettings() = runTest {
        val store = MemoryStringStore()
        val preferences = StoredPreferencesRepository(store)
        preferences.updateAngleUnit(AngleUnit.RADIANS)
        preferences.updateDecimalPlaces(3)
        preferences.updateReduceMotion(true)
        val loaded = StoredPreferencesRepository(store).getUserPreferences().first()
        assertEquals(AngleUnit.RADIANS, loaded.angleUnit)
        assertEquals(3, loaded.decimalPlaces)
        assertTrue(loaded.reduceMotion)
    }

    @Test fun damagedFieldsLeaveHealthySettingsAndKeepTheOriginal() = runTest {
        val store = MemoryStringStore()
        val original = """{"angleUnit":"FUTURE","decimalPlaces":"bad","memories":[{"value":"9"},{}],"usage":{"calculations":12}}"""
        store.put("preferences", original)
        val repository = StoredPreferencesRepository(store)
        val recovered = repository.getUserPreferences().first()
        assertEquals(AngleUnit.DEGREES, recovered.angleUnit)
        assertEquals(listOf(Memory("9")), recovered.memories)
        assertEquals(12, recovered.usage.calculations)
        repository.updateReduceMotion(true)
        assertEquals(recovered.copy(reduceMotion = true), StoredPreferencesRepository(store).getUserPreferences().first())
        assertEquals(original, store.get("preferences_recovery"))
    }

    @Test fun damagedHistoryRowDoesNotHideOtherEntries() = runTest {
        val store = MemoryStringStore()
        val original = """[{"id":4,"expression":"1+1","result":"2"},{"id":5,"expression":"bad"}]"""
        store.put("history", original)
        val repository = StoredHistoryRepository(store)
        assertEquals(listOf("2"), repository.getAllHistory().first().map { it.result })
        repository.insertCalculation(CalculationHistory(expression = "2+2", result = "4"))
        assertEquals(setOf("2", "4"), StoredHistoryRepository(store).getAllHistory().first().map { it.result }.toSet())
        assertEquals(original, store.get("history_recovery"))
    }

    @Test fun legacyGraphitePreferenceMigratesToNeutralWithoutLosingSettings() = runTest {
        val store = MemoryStringStore()
        store.put("preferences", """{"palette":"GRAPHITE","colorStyle":"VIBRANT","decimalPlaces":3}""")
        val preferences = StoredPreferencesRepository(store)
        val migrated = preferences.getUserPreferences().first()
        assertEquals(AppPalette.INDIGO, migrated.palette)
        assertEquals(ColorStyle.NEUTRAL, migrated.colorStyle)
        assertEquals(3, migrated.decimalPlaces)
        preferences.updateReduceMotion(true)
        assertEquals(migrated.copy(reduceMotion = true), StoredPreferencesRepository(store).getUserPreferences().first())
    }
}
