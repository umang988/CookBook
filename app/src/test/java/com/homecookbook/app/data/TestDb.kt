package com.homecookbook.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider

fun inMemoryDb(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
