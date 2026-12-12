package com.ankityadav.yadu

import android.app.Application
import com.ankityadav.yadu.memory.YaduDatabase

class YaduApplication : Application() {
    val database: YaduDatabase by lazy { YaduDatabase.getInstance(this) }
}
