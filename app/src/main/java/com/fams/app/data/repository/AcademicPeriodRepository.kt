package com.fams.app.data.repository

import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.AcademicPeriod
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

class AcademicPeriodRepository(
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) {
    private val periods = firestore.collection("academicPeriods")
    private val activePeriodConfig = firestore.collection("config").document("academicPeriod")

    suspend fun getAcademicPeriods(): Result<List<AcademicPeriod>> = try {
        val snapshot = periods.get().await()
        Result.success(
            snapshot.documents.map { document ->
                AcademicPeriod(
                    id = document.id,
                    academicYear = document.getString("academicYear") ?: "",
                    termName = document.getString("termName") ?: "",
                    startDate = document.getString("startDate") ?: "",
                    endDate = document.getString("endDate") ?: "",
                    isActive = document.getBoolean("isActive") ?: false
                )
            }.sortedWith(compareByDescending<AcademicPeriod> { it.academicYear }
                .thenBy { it.startDate })
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getActiveAcademicPeriod(): Result<AcademicPeriod?> = try {
        val config = activePeriodConfig.get().await()
        val activeId = config.getString("activePeriodId")
        if (activeId.isNullOrBlank()) {
            Result.success(null)
        } else {
            val activeDocument = periods.document(activeId).get().await()
            if (!activeDocument.exists() || activeDocument.getBoolean("isActive") != true) {
                Result.failure(IllegalStateException(
                    "The active academic period is missing. Select or create a valid period."
                ))
            } else {
                Result.success(
                    AcademicPeriod(
                        id = activeDocument.id,
                        academicYear = activeDocument.getString("academicYear") ?: "",
                        termName = activeDocument.getString("termName") ?: "",
                        startDate = activeDocument.getString("startDate") ?: "",
                        endDate = activeDocument.getString("endDate") ?: "",
                        isActive = activeDocument.getBoolean("isActive") ?: false
                    )
                )
            }
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getLegacyAcademicPeriodId(): Result<String?> = try {
        Result.success(activePeriodConfig.get().await().getString("legacyAcademicPeriodId"))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createAcademicPeriod(
        academicYear: String,
        termName: String,
        startDate: String,
        endDate: String
    ): Result<AcademicPeriod> {
        val year = academicYear.trim()
        val term = termName.trim()
        if (year.isBlank() || term.isBlank()) {
            return Result.failure(IllegalArgumentException("Academic year and term name are required."))
        }
        val dates = try {
            LocalDate.parse(startDate.trim()) to LocalDate.parse(endDate.trim())
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Enter valid dates in YYYY-MM-DD format.", e))
        }
        if (dates.first.isAfter(dates.second)) {
            return Result.failure(IllegalArgumentException("The end date must be on or after the start date."))
        }

        val existing = getAcademicPeriods().getOrElse { return Result.failure(it) }
        if (existing.any {
                it.academicYear.equals(year, ignoreCase = true) &&
                    it.termName.equals(term, ignoreCase = true)
            }
        ) {
            return Result.failure(IllegalArgumentException("That term already exists for this academic year."))
        }

        return try {
            val data = mapOf(
                "academicYear" to year,
                "termName" to term,
                "startDate" to startDate.trim(),
                "endDate" to endDate.trim(),
                "isActive" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val document = periods.add(data).await()
            Result.success(
                AcademicPeriod(
                    id = document.id,
                    academicYear = year,
                    termName = term,
                    startDate = startDate.trim(),
                    endDate = endDate.trim()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun activateAcademicPeriod(periodId: String): Result<Unit> = try {
        val targetRef = periods.document(periodId)
        firestore.runTransaction { transaction ->
            val target = transaction.get(targetRef)
            check(target.exists()) { "The selected academic period no longer exists." }

            val config = transaction.get(activePeriodConfig)
            val previousId = config.getString("activePeriodId")
            val previousRef = previousId
                ?.takeIf { it.isNotBlank() && it != periodId }
                ?.let(periods::document)
            val previous = previousRef?.let(transaction::get)

            previousRef?.let {
                if (previous?.exists() == true) {
                    transaction.set(it, mapOf("isActive" to false), SetOptions.merge())
                }
            }
            transaction.set(targetRef, mapOf("isActive" to true), SetOptions.merge())

            val configValues = mutableMapOf<String, Any>(
                "activePeriodId" to periodId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (config.getString("legacySchedulePeriodId").isNullOrBlank()) {
                configValues["legacySchedulePeriodId"] = periodId
            }
            if (config.getString("legacyAcademicPeriodId").isNullOrBlank()) {
                configValues["legacyAcademicPeriodId"] = periodId
            }
            transaction.set(activePeriodConfig, configValues, SetOptions.merge())
        }.await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
