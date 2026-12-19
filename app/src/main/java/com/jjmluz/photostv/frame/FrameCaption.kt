package com.jjmluz.photostv.frame

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * What the frame says about the photo on screen: the album it is from and the day it was taken,
 * e.g. "Cyprus · April 12, 2023"; just the day for a photo that comes from no album.
 */
fun frameCaption(albumTitle: String?, takenOn: LocalDate, locale: Locale): String {
    val date = takenOn.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
    return if (albumTitle.isNullOrBlank()) date else "$albumTitle · $date"
}
