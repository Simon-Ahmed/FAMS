package com.fams.app.domain.model

data class Subject(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val description: String = "",
    val creditHours: Int = 3,  // credit hours = sessions per week in the schedule
    val parentTrack: AcademicTrack = AcademicTrack.SHARED,
    val semester: Int = 1,
    val targetStreams: List<String> = emptyList() // empty = common course for parentTrack
) {
    fun appliesTo(section: Section, stream: AcademicStream?): Boolean {
        if (stream != null && stream.subjectIds.isNotEmpty()) {
            return id in stream.subjectIds
        }
        if (section.subjectIds.isNotEmpty()) {
            return id in section.subjectIds
        }
        return appliesToStream(stream, section.streamId, section.streamName)
    }

    fun appliesToStream(
        stream: AcademicStream?,
        sectionStreamId: String = "",
        sectionStreamName: String = ""
    ): Boolean {
        if (targetStreams.isNotEmpty()) {
            val streamName = stream?.name?.ifBlank { sectionStreamName } ?: sectionStreamName
            return sectionStreamId in targetStreams ||
                (streamName.isNotBlank() && targetStreams.any { it.equals(streamName, ignoreCase = true) })
        }
        if (parentTrack == AcademicTrack.SHARED || stream == null || stream.parentTrack == AcademicTrack.SHARED) {
            return true
        }
        return stream.parentTrack == parentTrack
    }
}
