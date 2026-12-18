package com.fams.app.data.export

import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.Grade
import com.fams.app.domain.model.User
import com.itextpdf.text.BaseColor
import com.itextpdf.text.Document
import com.itextpdf.text.Element
import com.itextpdf.text.Font
import com.itextpdf.text.PageSize
import com.itextpdf.text.Paragraph
import com.itextpdf.text.Phrase
import com.itextpdf.text.pdf.PdfPCell
import com.itextpdf.text.pdf.PdfPTable
import com.itextpdf.text.pdf.PdfWriter
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates PDF (iTextG) and Excel .xlsx (Apache POI) academic reports.
 */
object ReportExporter {

    private val titleFont = Font(Font.FontFamily.HELVETICA, 16f, Font.BOLD, BaseColor(25, 55, 109))
    private val sectionFont = Font(Font.FontFamily.HELVETICA, 12f, Font.BOLD, BaseColor.BLACK)
    private val bodyFont = Font(Font.FontFamily.HELVETICA, 10f, Font.NORMAL, BaseColor.DARK_GRAY)
    private val headerFont = Font(Font.FontFamily.HELVETICA, 10f, Font.BOLD, BaseColor.WHITE)
    private val headerBg = BaseColor(33, 82, 155)

    private fun timestampText(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    fun exportStudentTranscriptPdf(
        outputStream: OutputStream,
        student: User?,
        grades: List<Grade>,
        attendance: List<AttendanceRecord>
    ) {
        val alert = AcademicAnalytics.evaluateStudentRisk(grades, attendance)
        val subjects = AcademicAnalytics.summarizeBySubject(grades, attendance)

        val document = Document(PageSize.A4, 36f, 36f, 36f, 36f)
        PdfWriter.getInstance(document, outputStream)
        document.open()

        document.add(Paragraph("FAMS — Student Academic Transcript", titleFont))
        document.add(Paragraph("Generated: ${timestampText()}", bodyFont))
        document.add(Paragraph(" "))

        document.add(Paragraph("Student: ${student?.fullName ?: "Student"}", sectionFont))
        if (!student?.email.isNullOrBlank()) {
            document.add(Paragraph("Email: ${student?.email}", bodyFont))
        }
        val gpaText = alert.gpa?.let { String.format(Locale.US, "%.2f / 4.00", it) } ?: "N/A"
        val attText = alert.overallAttendanceRate?.let { "${it.toInt()}%" } ?: "N/A"
        document.add(Paragraph("GPA: $gpaText   |   Standing: ${alert.standing.label}   |   Attendance: $attText", bodyFont))
        document.add(Paragraph(" "))

        document.add(Paragraph("Subject Performance", sectionFont))
        document.add(Paragraph(" "))

        val table = PdfPTable(floatArrayOf(3.2f, 1.3f, 1.3f, 2.2f)).apply {
            widthPercentage = 100f
        }
        addHeaderRow(table, listOf("Subject", "Letter", "Score", "Attendance"))

        if (subjects.isEmpty()) {
            val emptyCell = PdfPCell(Phrase("No grades or attendance recorded yet.", bodyFont)).apply {
                colspan = 4
                setPadding(8f)
            }
            table.addCell(emptyCell)
        } else {
            subjects.forEach { subj ->
                val grade = subj.latestGrade
                val letter = grade?.let {
                    it.letterGrade.ifBlank { AcademicAnalytics.scoreToLetter(it.value) }
                } ?: "--"
                val score = grade?.let { "${it.value.toInt()}%" } ?: "--"
                val att = subj.attendanceRate?.let {
                    "${it.toInt()}% (${subj.attendedCount}/${subj.totalSessions})"
                } ?: "--"
                addBodyRow(table, listOf(subj.subjectName, letter, score, att))
            }
        }

        document.add(table)
        document.close()
    }

    fun exportAttendancePdf(
        outputStream: OutputStream,
        sectionLabel: String,
        dateLabel: String,
        records: List<AttendanceRecord>
    ) {
        val rate = AcademicAnalytics.calculateAttendanceRate(records)
        val summaries = AcademicAnalytics.summarizeStudentAttendanceRisk(records)
        val atRisk = summaries.filter { it.isAtRisk }

        val document = Document(PageSize.A4, 36f, 36f, 36f, 36f)
        PdfWriter.getInstance(document, outputStream)
        document.open()

        document.add(Paragraph("FAMS — Attendance Monitoring Report", titleFont))
        document.add(Paragraph("Generated: ${timestampText()}", bodyFont))
        document.add(Paragraph("Section: $sectionLabel   |   Date Filter: ${dateLabel.ifBlank { "All Dates" }}", bodyFont))
        document.add(Paragraph("Total Records: ${records.size}   |   Overall Rate: ${rate.toInt()}%   |   At-Risk (<75%): ${atRisk.size}", bodyFont))
        document.add(Paragraph(" "))

        document.add(Paragraph("Per-Student Attendance Summary", sectionFont))
        document.add(Paragraph(" "))

        val summaryTable = PdfPTable(floatArrayOf(3f, 1.5f, 1.5f, 1.5f)).apply {
            widthPercentage = 100f
        }
        addHeaderRow(summaryTable, listOf("Student", "Present/Total", "Rate", "Status"))
        if (summaries.isEmpty()) {
            val emptyCell = PdfPCell(Phrase("No attendance records found.", bodyFont)).apply {
                colspan = 4
                setPadding(8f)
            }
            summaryTable.addCell(emptyCell)
        } else {
            summaries.forEach { s ->
                addBodyRow(
                    summaryTable,
                    listOf(
                        s.studentName,
                        "${s.presentCount}/${s.totalSessions}",
                        "${s.attendanceRate.toInt()}%",
                        if (s.isAtRisk) "At-Risk" else "OK"
                    )
                )
            }
        }
        document.add(summaryTable)
        document.close()
    }

    fun exportAttendanceExcel(
        outputStream: OutputStream,
        sectionLabel: String,
        dateLabel: String,
        records: List<AttendanceRecord>
    ) {
        val workbook = XSSFWorkbook()
        try {
            val summarySheet = workbook.createSheet("Summary")
            val metaRow = summarySheet.createRow(0)
            metaRow.createCell(0).setCellValue("Section: $sectionLabel")
            metaRow.createCell(1).setCellValue("Date: ${dateLabel.ifBlank { "All" }}")
            metaRow.createCell(2).setCellValue("Generated: ${timestampText()}")

            val sumHeader = summarySheet.createRow(2)
            listOf("Student", "Section", "Present", "Total Sessions", "Rate %", "Status")
                .forEachIndexed { idx, title -> sumHeader.createCell(idx).setCellValue(title) }

            val summaries = AcademicAnalytics.summarizeStudentAttendanceRisk(records)
            summaries.forEachIndexed { index, s ->
                val row = summarySheet.createRow(index + 3)
                row.createCell(0).setCellValue(s.studentName)
                row.createCell(1).setCellValue(s.sectionId)
                row.createCell(2).setCellValue(s.presentCount.toDouble())
                row.createCell(3).setCellValue(s.totalSessions.toDouble())
                row.createCell(4).setCellValue(s.attendanceRate.toDouble())
                row.createCell(5).setCellValue(if (s.isAtRisk) "At-Risk (<75%)" else "OK")
            }

            val detailSheet = workbook.createSheet("Records")
            val detHeader = detailSheet.createRow(0)
            listOf("Date", "Student", "Section", "Subject", "Status")
                .forEachIndexed { idx, title -> detHeader.createCell(idx).setCellValue(title) }

            records.forEachIndexed { index, r ->
                val row = detailSheet.createRow(index + 1)
                row.createCell(0).setCellValue(r.date)
                row.createCell(1).setCellValue(r.studentName)
                row.createCell(2).setCellValue(r.sectionId)
                row.createCell(3).setCellValue(r.subjectName)
                row.createCell(4).setCellValue(r.status.value)
            }

            workbook.write(outputStream)
        } finally {
            workbook.close()
        }
    }

    private fun addHeaderRow(table: PdfPTable, headers: List<String>) {
        headers.forEach { text ->
            val cell = PdfPCell(Phrase(text, headerFont)).apply {
                backgroundColor = headerBg
                horizontalAlignment = Element.ALIGN_LEFT
                setPadding(6f)
            }
            table.addCell(cell)
        }
    }

    private fun addBodyRow(table: PdfPTable, values: List<String>) {
        values.forEach { text ->
            val cell = PdfPCell(Phrase(text, bodyFont)).apply {
                setPadding(6f)
            }
            table.addCell(cell)
        }
    }
}
