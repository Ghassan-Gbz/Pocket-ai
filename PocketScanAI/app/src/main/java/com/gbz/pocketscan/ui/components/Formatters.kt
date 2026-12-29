package com.gbz.pocketscan.ui.components

import com.gbz.pocketscan.domain.export.PdfExporter
import java.text.DateFormat
import java.util.Date

fun formatDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))
fun formatSize(bytes: Long): String = PdfExporter.formatSize(bytes)
fun pagesLabel(count: Int): String = if (count == 1) "1 page" else "$count pages"
