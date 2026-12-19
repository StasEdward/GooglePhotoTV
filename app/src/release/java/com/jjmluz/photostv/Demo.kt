package com.jjmluz.photostv

import android.app.Application
import com.jjmluz.photostv.data.PhotosApi
import okhttp3.Interceptor

// Release builds always use the real library; the demo lives in the debug source set.

fun demoApi(): PhotosApi? = null

fun demoImages(): Interceptor? = null

fun demoBars(app: Application) = Unit
