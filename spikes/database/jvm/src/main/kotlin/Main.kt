package dev.recto.spike.database

import dev.recto.data.CollectionFiles
import dev.recto.data.DataFolder
import dev.recto.data.DataPlatform
import dev.recto.data.desktop
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath

/** `bench <folder>`: the folder holds a `recto.db` made by the sample tool. `KillTest` does the killing. */
fun main(args: Array<String>) =
    runBlocking {
        check(args.size == 2 && args[0] == "bench") { "bench <folder>" }
        bench(
            CollectionFiles(DataPlatform.desktop(), DataFolder(args[1].toPath(normalize = true))),
            ::println,
        )
    }
